use serde::{Deserialize, Deserializer, Serialize};

use crate::error::DomainError;
use crate::money::CurrencyCode;
use crate::serde_helpers::null_default;

/// Personal savings target (e.g. "Stack 1,000,000 sats" or emergency fund in LAK/THB/USD).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SavingsGoal {
    pub id: String,
    #[serde(default, deserialize_with = "null_default")]
    pub owner: String,
    #[serde(default, deserialize_with = "null_default")]
    pub name: String,
    #[serde(default, deserialize_with = "null_default")]
    pub target_amount: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub current_amount: f64,
    #[serde(default, deserialize_with = "null_default")]
    pub currency: CurrencyCode,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub deadline: Option<i64>,
    #[serde(default = "default_goal_icon", deserialize_with = "null_goal_icon")]
    pub icon: String,
    #[serde(default = "default_goal_color", deserialize_with = "null_goal_color")]
    pub color: String,
    #[serde(default, deserialize_with = "null_default")]
    pub is_completed: bool,
    #[serde(alias = "created_at", default, deserialize_with = "null_default")]
    pub created_at: i64,
    #[serde(alias = "updated_at", default, deserialize_with = "null_default")]
    pub updated_at: i64,
}

fn default_goal_icon() -> String {
    "🎯".to_string()
}

fn null_goal_icon<'de, D>(deserializer: D) -> Result<String, D::Error>
where
    D: Deserializer<'de>,
{
    Ok(Option::<String>::deserialize(deserializer)?
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(default_goal_icon))
}

fn default_goal_color() -> String {
    "#20C4D8".to_string()
}

fn null_goal_color<'de, D>(deserializer: D) -> Result<String, D::Error>
where
    D: Deserializer<'de>,
{
    Ok(Option::<String>::deserialize(deserializer)?
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(default_goal_color))
}

impl SavingsGoal {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation("goal name is required".into()));
        }
        if !self.target_amount.is_finite() || self.target_amount <= 0.0 {
            return Err(DomainError::Validation(
                "goal targetAmount must be positive".into(),
            ));
        }
        if !self.current_amount.is_finite() || self.current_amount < 0.0 {
            return Err(DomainError::Validation(
                "goal currentAmount must be non-negative".into(),
            ));
        }
        Ok(())
    }
}

/// Evaluated savings goal progress for UI cards across all platforms.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GoalProgress {
    pub goal_id: String,
    pub current: f64,
    pub target: f64,
    pub remaining: f64,
    pub percentage: f64,
    pub completed: bool,
}

pub fn evaluate_goal_progress(goal: &SavingsGoal) -> GoalProgress {
    let target = goal.target_amount.max(0.0);
    let current = goal.current_amount.max(0.0);
    let percentage = if target > 0.0 {
        (current / target) * 100.0
    } else {
        0.0
    };
    GoalProgress {
        goal_id: goal.id.clone(),
        current,
        target,
        remaining: (target - current).max(0.0),
        percentage,
        completed: goal.is_completed || (target > 0.0 && current >= target),
    }
}
