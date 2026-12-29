from pydantic import BaseModel, Field


class CheckoutRequest(BaseModel):
    device_hash: str = Field(min_length=8, max_length=128)
    referral_code: str | None = Field(default=None, max_length=32)
    amount_etb: int = 95


class CheckoutResponse(BaseModel):
    tx_ref: str
    checkout_url: str


class PollResponse(BaseModel):
    status: str
    token: str | None = None


class LicenseVerifyRequest(BaseModel):
    token: str


class LicenseVerifyResponse(BaseModel):
    valid: bool
    device_hash: str | None = None

