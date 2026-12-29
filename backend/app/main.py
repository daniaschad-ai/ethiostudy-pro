import hashlib
import hmac
import json
import os
import secrets
import uuid
from datetime import datetime, timedelta, timezone
from typing import Any

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Query, Request
from fastapi.responses import StreamingResponse
from sqlalchemy import text
from sqlalchemy.ext.asyncio import AsyncSession, create_async_engine
from sqlalchemy.orm import sessionmaker

from .crypto_license import signer_from_environment
from .schemas import (
    CheckoutRequest,
    CheckoutResponse,
    LicenseVerifyRequest,
    LicenseVerifyResponse,
    PollResponse,
)

DATABASE_URL = os.getenv("DATABASE_URL", "sqlite+aiosqlite:///./ethiostudy.db")
engine = create_async_engine(DATABASE_URL)
SessionLocal = sessionmaker(engine, class_=AsyncSession, expire_on_commit=False)
signer = signer_from_environment()
app = FastAPI(title="Real Chat")

SYSTEM_PROMPT = (
    "You are Real Chat, a helpful general-purpose AI assistant. "
    "Answer accurately and clearly. Use structured Markdown headings, short "
    "paragraphs, bullet lists, and code blocks when useful. Avoid messy output."
)


async def db() -> Any:
    async with SessionLocal() as session:
        yield session


@app.post("/api/study/stream")
async def study_stream(payload: dict[str, Any]):
    provider_url = os.getenv("STUDY_ENGINE_PROVIDER_URL")
    if not provider_url:
        raise HTTPException(status_code=503, detail="Study engine unavailable")

    prompt = payload.get("prompt")
    pass_index = payload.get("pass_index", 0)
    if not isinstance(prompt, str) or not prompt.strip():
        raise HTTPException(status_code=400, detail="Prompt required")

    headers = {"Accept": "text/event-stream"}
    api_key = os.getenv("STUDY_ENGINE_API_KEY")
    if api_key:
        headers["Authorization"] = f"Bearer {api_key}"

    upstream_payload = {
        "prompt": prompt,
        "pass_index": pass_index,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": prompt},
        ],
    }

    async def stream() -> Any:
        async with httpx.AsyncClient(timeout=None) as client:
            async with client.stream(
                "POST",
                provider_url,
                headers=headers,
                json=upstream_payload,
            ) as response:
                if response.status_code not in {200, 201}:
                    yield "event: error\ndata: Study engine unavailable\n\n"
                    return
                async for line in response.aiter_lines():
                    if not line.startswith("data:"):
                        continue
                    data = line[5:].strip()
                    if not data or data == "[DONE]":
                        continue
                    try:
                        value = json.loads(data)
                    except json.JSONDecodeError:
                        yield f"data: {json.dumps({'text': data})}\n\n"
                        continue
                    text = _extract_stream_text(value)
                    if text:
                        yield f"data: {json.dumps({'text': text})}\n\n"

    return StreamingResponse(stream(), media_type="text/event-stream")


def _extract_stream_text(value: Any) -> str:
    if isinstance(value, str):
        return value
    if not isinstance(value, dict):
        return ""
    for key in ("text", "content", "output_text"):
        text = value.get(key)
        if isinstance(text, str):
            return text
    delta = value.get("delta")
    if isinstance(delta, dict) and isinstance(delta.get("content"), str):
        return delta["content"]
    choices = value.get("choices")
    if isinstance(choices, list) and choices:
        choice = choices[0]
        if isinstance(choice, dict):
            delta = choice.get("delta")
            if isinstance(delta, dict) and isinstance(delta.get("content"), str):
                return delta["content"]
            message = choice.get("message")
            if isinstance(message, dict) and isinstance(message.get("content"), str):
                return message["content"]
    return ""


async def payment_verify(tx_ref: str) -> dict:
    url = os.getenv("PAYMENT_VERIFY_URL")
    if not url:
        raise HTTPException(status_code=503, detail="Payment verification unavailable")
    async with httpx.AsyncClient(timeout=10) as client:
        response = await client.get(url, params={"tx_ref": tx_ref})
    response.raise_for_status()
    data = response.json()
    if data.get("status") not in {"pending", "paid", "failed"}:
        raise HTTPException(status_code=502, detail="Invalid payment response")
    return data


def _valid_webhook(body: bytes, signature: str | None) -> bool:
    secret = os.getenv("PAYMENT_WEBHOOK_SECRET", "")
    return bool(secret and signature) and hmac.compare_digest(
        hmac.new(secret.encode(), body, hashlib.sha256).hexdigest(),
        signature or "",
    )


@app.post("/api/checkout/init", response_model=CheckoutResponse)
async def checkout(payload: CheckoutRequest, session: AsyncSession = Depends(db)):
    if payload.amount_etb != 95:
        raise HTTPException(status_code=400, detail="Amount must be 95 ETB")
    tx_ref = f"ESP-{uuid.uuid4().hex}"
    await session.execute(
        text(
            """
            INSERT INTO orders
                (tx_ref, device_hash, referral_code, amount_etb, status, created_at)
            VALUES (:tx_ref, :device_hash, :referral_code, 95, 'pending', now())
            """
        ),
        {
            "tx_ref": tx_ref,
            "device_hash": payload.device_hash,
            "referral_code": payload.referral_code,
        },
    )
    await session.commit()
    checkout_base = os.getenv("PAYMENT_CHECKOUT_URL", "https://pay.example.invalid")
    return {
        "tx_ref": tx_ref,
        "checkout_url": f"{checkout_base}?tx_ref={tx_ref}",
    }


@app.post("/api/webhooks/payment")
async def payment_webhook(
    request: Request,
    session: AsyncSession = Depends(db),
    x_signature: str | None = Header(default=None, alias="X-Signature"),
):
    body = await request.body()
    if not _valid_webhook(body, x_signature):
        raise HTTPException(status_code=401, detail="Invalid signature")
    event = await request.json()
    tx_ref = event.get("tx_ref")
    if not isinstance(tx_ref, str) or not tx_ref:
        raise HTTPException(status_code=400, detail="tx_ref required")

    verified = await payment_verify(tx_ref)
    if verified["status"] != "paid":
        await session.execute(
            text("UPDATE orders SET status = :status WHERE tx_ref = :tx_ref AND status = 'pending'"),
            {"tx_ref": tx_ref, "status": verified["status"]},
        )
        await session.commit()
        return {"status": verified["status"]}

    async with session.begin():
        order = (
            await session.execute(
                text(
                    """
                    SELECT tx_ref, device_hash, referral_code, status
                    FROM orders WHERE tx_ref = :tx_ref FOR UPDATE
                    """
                ),
                {"tx_ref": tx_ref},
            )
        ).mappings().first()
        if not order:
            raise HTTPException(status_code=404, detail="Order not found")
        if order["status"] == "paid":
            return {"status": "paid", "idempotent": True}
        if order["status"] != "pending":
            raise HTTPException(status_code=409, detail="Order cannot transition to paid")

        token = signer.sign(order["device_hash"], tx_ref)
        await session.execute(
            text(
                """
                INSERT INTO licenses (device_hash, tx_ref, token, issued_at)
                VALUES (:device_hash, :tx_ref, :token, now())
                ON CONFLICT (device_hash) DO UPDATE SET tx_ref = EXCLUDED.tx_ref,
                    token = EXCLUDED.token, issued_at = EXCLUDED.issued_at
                """
            ),
            {"device_hash": order["device_hash"], "tx_ref": tx_ref, "token": token},
        )
        await session.execute(
            text("UPDATE orders SET status = 'paid', provider_ref = :provider_ref WHERE tx_ref = :tx_ref"),
            {"tx_ref": tx_ref, "provider_ref": verified.get("provider_ref")},
        )
        if order["referral_code"]:
            held_until = datetime.now(timezone.utc) + timedelta(days=7)
            await session.execute(
                text(
                    """
                    INSERT INTO referral_ledger
                        (tx_ref, referral_code, amount_etb, status, held_until)
                    VALUES (:tx_ref, :referral_code, 20, 'held', :held_until)
                    ON CONFLICT (tx_ref) DO NOTHING
                    """
                ),
                {
                    "tx_ref": tx_ref,
                    "referral_code": order["referral_code"],
                    "held_until": held_until,
                },
            )
            await session.execute(
                text(
                    """
                    UPDATE affiliates
                    SET balance_etb = balance_etb + 20,
                        total_sales = total_sales + 95
                    WHERE code = :code
                    """
                ),
                {"code": order["referral_code"]},
            )
    return {"status": "paid"}


@app.get("/api/license/poll", response_model=PollResponse)
async def poll_license(
    tx_ref: str = Query(min_length=1),
    session: AsyncSession = Depends(db),
):
    row = (
        await session.execute(
            text(
                """
                SELECT o.status, l.token
                FROM orders o
                LEFT JOIN licenses l ON l.tx_ref = o.tx_ref
                WHERE o.tx_ref = :tx_ref
                """
            ),
            {"tx_ref": tx_ref},
        )
    ).mappings().first()
    if not row:
        raise HTTPException(status_code=404, detail="Order not found")
    return {"status": row["status"], "token": row["token"] if row["status"] == "paid" else None}


@app.post("/api/license/verify", response_model=LicenseVerifyResponse)
async def verify_license(payload: LicenseVerifyRequest):
    claims = signer.verify(payload.token)
    return {"valid": claims is not None, "device_hash": claims.get("device_hash") if claims else None}

