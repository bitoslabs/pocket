use serde::{Deserialize, Serialize};

use crate::error::DomainError;
use crate::money::CurrencyCode;
use crate::serde_helpers::{null_default, null_one_u32, null_true};
use crate::transaction::TxType;

const MS_PER_DAY: i64 = 86_400_000;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum RecurringFrequency {
    Daily,
    Weekly,
    #[default]
    Monthly,
    Yearly,
}

/// Recurring transaction template matching `apps/web/js/services/recurring-service.js`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RecurringRule {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, deserialize_with = "null_default")]
    pub name: String,
    #[serde(default, deserialize_with = "null_default")]
    pub description: String,
    #[serde(default, deserialize_with = "null_default")]
    pub amount: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub unit: CurrencyCode,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub account_id: Option<String>,
    #[serde(rename = "type", default, deserialize_with = "null_default")]
    pub tx_type: TxType,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub category_id: Option<String>,
    #[serde(default, deserialize_with = "null_default")]
    pub frequency: RecurringFrequency,
    #[serde(default = "default_interval", deserialize_with = "null_one_u32")]
    pub interval: u32,
    #[serde(default, deserialize_with = "null_default")]
    pub start_date: i64,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub end_date: Option<i64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub count: Option<u32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub day_of_week: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub day_of_month: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub month_of_year: Option<u8>,
    #[serde(default = "default_true", deserialize_with = "null_true")]
    pub is_active: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub last_generated: Option<i64>,
    #[serde(default, deserialize_with = "null_default")]
    pub next_due: i64,
    #[serde(default, deserialize_with = "null_default")]
    pub generated_count: u32,
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

fn default_interval() -> u32 {
    1
}

fn default_true() -> bool {
    true
}

impl RecurringRule {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation(
                "recurring rule name is required".into(),
            ));
        }
        if !self.amount.is_finite() || self.amount <= 0.0 {
            return Err(DomainError::Validation(
                "recurring amount must be positive".into(),
            ));
        }
        if self.interval == 0 {
            return Err(DomainError::Validation(
                "recurring interval must be >= 1".into(),
            ));
        }
        Ok(())
    }

    /// Compute the next due timestamp (ms) after `from_ms`.
    pub fn advance_due_ms(&self, from_ms: i64) -> i64 {
        let n = i64::from(self.interval.max(1));
        match self.frequency {
            RecurringFrequency::Daily => from_ms + n * MS_PER_DAY,
            RecurringFrequency::Weekly => from_ms + n * 7 * MS_PER_DAY,
            RecurringFrequency::Monthly => from_ms + n * 30 * MS_PER_DAY,
            RecurringFrequency::Yearly => from_ms + n * 365 * MS_PER_DAY,
        }
    }
}
