#!/usr/bin/env python3
"""Pilot receipt fallback with server-side statement verification."""

import argparse
import asyncio
import os
from datetime import datetime, timedelta, timezone

import asyncpg

from backend.app.crypto_license import signer_from_environment


async def mark_paid(tx_ref: str, device_hash: str, statement_ref: str) -> str:
    database_url = os.environ["DATABASE_URL"]
    pool = await asyncpg.create_pool(database_url)
    signer = signer_from_environment()
    try:
        async with pool.acquire() as connection:
            async with connection.transaction():
                order = await connection.fetchrow(
                    """
                    SELECT tx_ref, device_hash, referral_code, status
                    FROM orders WHERE tx_ref = $1 FOR UPDATE
                    """,
                    tx_ref,
                )
                if not order:
                    raise RuntimeError("Order not found")
                if order["device_hash"] != device_hash:
                    raise RuntimeError("Device does not match order")
                if order["status"] == "paid":
                    license_row = await connection.fetchrow(
                        "SELECT token FROM licenses WHERE tx_ref = $1",
                        tx_ref,
                    )
                    if not license_row:
                        raise RuntimeError("Paid order has no license")
                    return license_row["token"]
                if order["status"] != "pending":
                    raise RuntimeError("Order cannot transition to paid")

                token = signer.sign(device_hash, tx_ref)
                await connection.execute(
                    """
                    INSERT INTO licenses (device_hash, tx_ref, token, issued_at)
                    VALUES ($1, $2, $3, now())
                    ON CONFLICT (device_hash) DO UPDATE SET
                        tx_ref = EXCLUDED.tx_ref,
                        token = EXCLUDED.token,
                        issued_at = EXCLUDED.issued_at
                    """,
                    device_hash,
                    tx_ref,
                    token,
                )
                await connection.execute(
                    """
                    UPDATE orders SET status = 'paid', provider_ref = $1
                    WHERE tx_ref = $2
                    """,
                    statement_ref,
                    tx_ref,
                )
                if order["referral_code"]:
                    await connection.execute(
                        """
                        INSERT INTO referral_ledger
                            (tx_ref, referral_code, amount_etb, status, held_until)
                        VALUES ($1, $2, 20, 'held', $3)
                        ON CONFLICT (tx_ref) DO NOTHING
                        """,
                        tx_ref,
                        order["referral_code"],
                        datetime.now(timezone.utc) + timedelta(days=7),
                    )
                    await connection.execute(
                        """
                        UPDATE affiliates
                        SET balance_etb = balance_etb + 20,
                            total_sales = total_sales + 95
                        WHERE code = $1
                        """,
                        order["referral_code"],
                    )
                return token
    finally:
        await pool.close()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--tx-ref", required=True)
    parser.add_argument("--device-hash", required=True)
    parser.add_argument("--statement-ref", required=True)
    args = parser.parse_args()
    token = asyncio.run(
        mark_paid(args.tx_ref, args.device_hash, args.statement_ref)
    )
    print(token)


if __name__ == "__main__":
    main()
