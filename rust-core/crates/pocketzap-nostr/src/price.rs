//! BTC ⇄ fiat exchange-rate service parity with `apps/web/js/services/price-service.js`.
//!
//! `BTC/{cur} = BTC/USD (Coinbase, CoinGecko fallback) × USD→{cur} (open.er-api.com)`.
//! Cached per currency by the FFI facade; failures keep the last good rate.

use std::time::Duration;

use serde::{Deserialize, Serialize};
use serde_json::Value;
use thiserror::Error;

use crate::crypto::now_ms;

const COINBASE_SPOT: &str = "https://api.coinbase.com/v2/prices/BTC-USD/spot";
const COINGECKO_SPOT: &str =
    "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd";
const FX_LATEST: &str = "https://open.er-api.com/v6/latest/USD";

#[derive(Debug, Error)]
pub enum PriceError {
    #[error("network error: {0}")]
    Network(String),
    #[error("no BTC/USD rate available")]
    NoBtcUsd,
    #[error("no USD/{0} rate available")]
    NoFx(String),
    #[error("BTC price is not defined for native currency {0}")]
    NativeCurrency(String),
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PriceQuote {
    pub currency: String,
    pub btc_rate: f64,
    pub btc_usd: f64,
    pub updated_at_ms: i64,
}

fn http_json(url: &str) -> Result<Value, PriceError> {
    let response = ureq::get(url)
        .timeout(Duration::from_secs(10))
        .call()
        .map_err(|e| PriceError::Network(e.to_string()))?;
    response
        .into_json::<Value>()
        .map_err(|e| PriceError::Network(e.to_string()))
}

/// BTC spot price in USD. Coinbase first, CoinGecko fallback.
pub fn fetch_btc_usd() -> Result<f64, PriceError> {
    if let Ok(value) = http_json(COINBASE_SPOT) {
        if let Some(amount) = value
            .get("data")
            .and_then(|d| d.get("amount"))
            .and_then(Value::as_str)
            .and_then(|s| s.parse::<f64>().ok())
        {
            if amount.is_finite() && amount > 0.0 {
                return Ok(amount);
            }
        }
    }

    let value = http_json(COINGECKO_SPOT)?;
    let usd = value
        .get("bitcoin")
        .and_then(|b| b.get("usd"))
        .and_then(Value::as_f64);
    match usd {
        Some(v) if v.is_finite() && v > 0.0 => Ok(v),
        _ => Err(PriceError::NoBtcUsd),
    }
}

/// USD → `currency` FX rate (covers LAK, VND, THB, ...).
pub fn fetch_usd_fx(currency: &str) -> Result<f64, PriceError> {
    let code = currency.trim().to_uppercase();
    if code == "USD" {
        return Ok(1.0);
    }
    let value = http_json(FX_LATEST)?;
    let rate = value
        .get("rates")
        .and_then(|rates| rates.get(&code))
        .and_then(Value::as_f64);
    match rate {
        Some(v) if v.is_finite() && v > 0.0 => Ok(v),
        _ => Err(PriceError::NoFx(code)),
    }
}

/// BTC spot price in `currency` = BTC/USD × USD→`currency`.
pub fn fetch_btc_rate(currency: &str) -> Result<PriceQuote, PriceError> {
    let code = currency.trim().to_uppercase();
    if matches!(code.as_str(), "SATS" | "BTC") {
        return Err(PriceError::NativeCurrency(code));
    }
    let btc_usd = fetch_btc_usd()?;
    let fx = fetch_usd_fx(&code)?;
    let rate = btc_usd * fx;
    if !rate.is_finite() || rate <= 0.0 {
        return Err(PriceError::NoFx(code));
    }
    Ok(PriceQuote {
        currency: code,
        btc_rate: rate,
        btc_usd,
        updated_at_ms: now_ms(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn usd_fx_is_identity() {
        assert_eq!(fetch_usd_fx("USD").unwrap(), 1.0);
        assert_eq!(fetch_usd_fx("usd").unwrap(), 1.0);
    }

    #[test]
    fn native_currency_is_rejected() {
        assert!(matches!(
            fetch_btc_rate("SATS"),
            Err(PriceError::NativeCurrency(_))
        ));
    }
}
