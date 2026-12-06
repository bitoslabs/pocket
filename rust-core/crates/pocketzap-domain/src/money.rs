use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

/// Satoshis per 1 BTC.
pub const SATS_PER_BTC: i64 = 100_000_000;

/// Supported currency codes. Uses uppercase ISO-4217 codes plus `SATS` and `BTC`.
#[derive(Debug, Clone, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize, Default)]
#[serde(rename_all = "UPPERCASE")]
pub enum CurrencyCode {
    #[default]
    Sats,
    Btc,
    Lak,
    Thb,
    Usd,
    Eur,
    Jpy,
    #[serde(untagged)]
    Other(String),
}

impl CurrencyCode {
    pub fn parse(raw: &str) -> Self {
        match raw.trim().to_uppercase().as_str() {
            "" | "SATS" | "SAT" => Self::Sats,
            "BTC" => Self::Btc,
            "LAK" => Self::Lak,
            "THB" => Self::Thb,
            "USD" => Self::Usd,
            "EUR" => Self::Eur,
            "JPY" => Self::Jpy,
            other => Self::Other(other.to_string()),
        }
    }

    pub fn code(&self) -> &str {
        match self {
            Self::Sats => "SATS",
            Self::Btc => "BTC",
            Self::Lak => "LAK",
            Self::Thb => "THB",
            Self::Usd => "USD",
            Self::Eur => "EUR",
            Self::Jpy => "JPY",
            Self::Other(code) => code.as_str(),
        }
    }

    /// Number of decimal places for display/minor-unit scaling.
    pub fn decimals(&self) -> u8 {
        match self {
            Self::Sats | Self::Lak | Self::Jpy => 0,
            Self::Btc => 8,
            Self::Thb | Self::Usd | Self::Eur | Self::Other(_) => 2,
        }
    }

    /// True if currency is native Bitcoin/sats (not fiat).
    pub fn is_native_btc(&self) -> bool {
        matches!(self, Self::Sats | Self::Btc)
    }
}

/// Exact integer money value in the currency's smallest unit (e.g. whole sats for SATS,
/// whole Kip for LAK, cents for USD/THB) to eliminate IEEE-754 float drift across platforms.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MoneyAmount {
    pub minor_units: i64,
    pub currency: CurrencyCode,
}

impl MoneyAmount {
    pub fn new(minor_units: i64, currency: CurrencyCode) -> Self {
        Self {
            minor_units,
            currency,
        }
    }

    pub fn sats(amount: i64) -> Self {
        Self::new(amount, CurrencyCode::Sats)
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RateSource {
    Auto,
    Manual,
}

/// Cached BTC exchange rates (fiat per 1 BTC) keyed by uppercase currency code.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BtcRates {
    pub rates: BTreeMap<String, f64>,
    pub updated_at_ms: i64,
}

/// Convert satoshis to fiat major units using fiat-per-BTC rate.
pub fn sats_to_fiat(sats: i64, btc_rate: f64) -> Option<f64> {
    if !btc_rate.is_finite() || btc_rate <= 0.0 {
        return None;
    }
    Some((sats as f64 / SATS_PER_BTC as f64) * btc_rate)
}

/// Convert fiat major units to whole satoshis (rounded to nearest sat).
pub fn fiat_to_sats(fiat_amount: f64, btc_rate: f64) -> Option<i64> {
    if !fiat_amount.is_finite() || !btc_rate.is_finite() || btc_rate <= 0.0 {
        return None;
    }
    Some(((fiat_amount / btc_rate) * SATS_PER_BTC as f64).round() as i64)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn currency_decimals_match_web_rules() {
        assert_eq!(CurrencyCode::Sats.decimals(), 0);
        assert_eq!(CurrencyCode::Lak.decimals(), 0);
        assert_eq!(CurrencyCode::Usd.decimals(), 2);
        assert_eq!(CurrencyCode::Thb.decimals(), 2);
        assert_eq!(CurrencyCode::Btc.decimals(), 8);
    }

    #[test]
    fn sats_fiat_roundtrip() {
        // 100 sats at 500,000,000 LAK/BTC => 500 LAK
        let lak = sats_to_fiat(100, 500_000_000.0).unwrap();
        assert!((lak - 500.0).abs() < 1e-6);
        let back = fiat_to_sats(lak, 500_000_000.0).unwrap();
        assert_eq!(back, 100);
    }
}
