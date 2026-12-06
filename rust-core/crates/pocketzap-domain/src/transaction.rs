use serde::{Deserialize, Serialize};

use crate::error::DomainError;
use crate::money::CurrencyCode;
use crate::serde_helpers::null_default;

/// Supported transaction types matching `apps/web/js/utils/ledger.js`.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum TxType {
    Income,
    #[default]
    Expense,
    Transfer,
    Investment,
    InvestmentReturn,
    Adjustment,
}

impl TxType {
    pub fn is_non_operating(self) -> bool {
        matches!(
            self,
            Self::Transfer | Self::Investment | Self::InvestmentReturn | Self::Adjustment
        )
    }
}

/// Direction for `TxType::Adjustment`.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AdjustmentDirection {
    #[default]
    In,
    Out,
}

/// Supported investment asset subtypes.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AssetSubtype {
    Stock,
    Bitcoin,
    #[default]
    Crypto,
    Fund,
    Gold,
    Business,
    Property,
}

/// Cash account (e.g. BCEL LAK, Lightning Wallet SATS, Cash THB).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LedgerAccount {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, deserialize_with = "null_default")]
    pub name: String,
    #[serde(default, deserialize_with = "null_default")]
    pub currency: CurrencyCode,
    #[serde(default, deserialize_with = "null_default")]
    pub opening_balance: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub is_default: bool,
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

impl LedgerAccount {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation("account name is required".into()));
        }
        if !self.opening_balance.is_finite() {
            return Err(DomainError::Validation(
                "opening balance must be a finite number".into(),
            ));
        }
        Ok(())
    }
}

/// Investment asset tracked by cost basis and quantity.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InvestmentAsset {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, deserialize_with = "null_default")]
    pub name: String,
    #[serde(default, deserialize_with = "null_default")]
    pub subtype: AssetSubtype,
    #[serde(default, deserialize_with = "null_default")]
    pub symbol: String,
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

impl InvestmentAsset {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation("asset name is required".into()));
        }
        Ok(())
    }
}

/// Unified PocketZap transaction record (manual ledger entry or inbound Nostr zap receipt).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Transaction {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(rename = "type", default, deserialize_with = "null_default")]
    pub tx_type: TxType,
    /// Positive amount in `unit` (defaults to SATS for legacy zap records).
    #[serde(default, deserialize_with = "null_default")]
    pub amount: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub unit: CurrencyCode,
    /// Optional fiat snapshot at time of entry (for multi-currency history).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub fiat_amount: Option<f64>,
    #[serde(alias = "currency", default, skip_serializing_if = "Option::is_none")]
    pub fiat_currency: Option<CurrencyCode>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sats_amount: Option<i64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub description: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub category: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub direction: Option<AdjustmentDirection>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub account_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub from_account_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub to_account_id: Option<String>,
    /// Destination amount for cross-currency transfers (e.g. LAK -> SATS).
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub target_amount: Option<f64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub asset_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub asset_quantity: Option<f64>,
    #[serde(default, deserialize_with = "null_default", skip_serializing_if = "Vec::is_empty")]
    pub tags: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub attachment_url: Option<String>,
    // Inbound Zap receipt metadata (kind 9735)
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sender: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub sender_pubkey: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub recipient: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bolt11: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub preimage: Option<String>,
    #[serde(alias = "event_id", default, skip_serializing_if = "Option::is_none")]
    pub event_id: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub relay: Option<String>,
    #[serde(default, deserialize_with = "null_default")]
    pub is_manual: bool,
    /// Unix timestamp (seconds or milliseconds; normalized by `to_ms`).
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

impl Transaction {
    pub fn validate(&self, accounts: &[LedgerAccount]) -> Result<(), DomainError> {
        if !self.amount.is_finite() || self.amount <= 0.0 {
            return Err(DomainError::Validation(
                "transaction amount must be a positive finite number".into(),
            ));
        }

        if self.tx_type == TxType::Transfer {
            let from_id = self
                .from_account_id
                .as_deref()
                .ok_or_else(|| DomainError::Validation("transfer requires fromAccountId".into()))?;
            let to_id = self
                .to_account_id
                .as_deref()
                .ok_or_else(|| DomainError::Validation("transfer requires toAccountId".into()))?;
            if from_id == to_id {
                return Err(DomainError::Validation(
                    "transfer source and destination accounts must differ".into(),
                ));
            }
            if let (Some(from_acc), Some(to_acc)) = (
                accounts.iter().find(|a| a.id == from_id),
                accounts.iter().find(|a| a.id == to_id),
            ) {
                if from_acc.currency != to_acc.currency {
                    let valid_target = self
                        .target_amount
                        .is_some_and(|v| v.is_finite() && v > 0.0);
                    if !valid_target {
                        return Err(DomainError::CrossCurrencyTransfer {
                            from: from_acc.currency.code().to_string(),
                            to: to_acc.currency.code().to_string(),
                        });
                    }
                }
            }
        }

        if matches!(self.tx_type, TxType::Investment | TxType::InvestmentReturn)
            && self.asset_id.as_deref().unwrap_or("").trim().is_empty()
        {
            return Err(DomainError::Validation(
                "investment transactions require assetId".into(),
            ));
        }

        Ok(())
    }
}
