import base64
import json
import os
import time
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import (
    Ed25519PrivateKey,
    Ed25519PublicKey,
)


def _b64(value: bytes) -> str:
    return base64.urlsafe_b64encode(value).rstrip(b"=").decode("ascii")


def _unb64(value: str) -> bytes:
    return base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))


class LicenseSigner:
    def __init__(self, private_key_base64: str | None = None) -> None:
        if private_key_base64:
            key_bytes = _unb64(private_key_base64)
            self.private_key = Ed25519PrivateKey.from_private_bytes(key_bytes)
        else:
            self.private_key = Ed25519PrivateKey.generate()

    @property
    def public_key_base64(self) -> str:
        raw = self.private_key.public_key().public_bytes(
            encoding=serialization.Encoding.Raw,
            format=serialization.PublicFormat.Raw,
        )
        return _b64(raw)

    def sign(self, device_hash: str, tx_ref: str, ttl_seconds: int = 60 * 60 * 24 * 365) -> str:
        payload = json.dumps(
            {
                "device_hash": device_hash,
                "tx_ref": tx_ref,
                "issued_at": int(time.time()),
                "expires_at": int(time.time()) + ttl_seconds,
            },
            separators=(",", ":"),
            sort_keys=True,
        ).encode()
        signature = self.private_key.sign(payload)
        return f"{_b64(payload)}.{_b64(signature)}"

    def verify(self, token: str) -> dict | None:
        try:
            payload_b64, signature_b64 = token.split(".", 1)
            payload = _unb64(payload_b64)
            signature = _unb64(signature_b64)
            self.private_key.public_key().verify(signature, payload)
            claims = json.loads(payload)
            if claims["expires_at"] < int(time.time()):
                return None
            return claims
        except (ValueError, TypeError, json.JSONDecodeError):
            return None


def signer_from_environment() -> LicenseSigner:
    return LicenseSigner(os.getenv("LICENSE_ED25519_PRIVATE_KEY"))

