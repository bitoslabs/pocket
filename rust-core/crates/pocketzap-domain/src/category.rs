use serde::{Deserialize, Serialize};

use crate::error::DomainError;
use crate::owner::GUEST_OWNER;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum CategoryType {
    Income,
    Expense,
    Both,
}

/// Transaction category (built-in or user-created custom category).
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Category {
    pub id: String,
    #[serde(default)]
    pub owner: String,
    pub name: String,
    pub icon: String,
    pub color: String,
    #[serde(rename = "type")]
    pub category_type: CategoryType,
    #[serde(default)]
    pub is_custom: bool,
    #[serde(default)]
    pub created_at: i64,
    #[serde(default)]
    pub updated_at: i64,
}

impl Category {
    pub fn validate(&self) -> Result<(), DomainError> {
        if self.name.trim().is_empty() {
            return Err(DomainError::Validation("category name is required".into()));
        }
        Ok(())
    }
}

/// Built-in default categories matching `apps/web/js/services/category-service.js`.
pub fn default_categories() -> Vec<Category> {
    let defs = [
        (
            "food",
            "Food & Dining",
            "🍔",
            "#FF6B6B",
            CategoryType::Expense,
        ),
        (
            "transport",
            "Transportation",
            "🚗",
            "#4ECDC4",
            CategoryType::Expense,
        ),
        (
            "shopping",
            "Shopping",
            "🛍️",
            "#45B7D1",
            CategoryType::Expense,
        ),
        (
            "entertainment",
            "Entertainment",
            "🎮",
            "#96CEB4",
            CategoryType::Expense,
        ),
        (
            "bills",
            "Bills & Utilities",
            "📄",
            "#FFEAA7",
            CategoryType::Expense,
        ),
        (
            "healthcare",
            "Healthcare",
            "🏥",
            "#DDA0DD",
            CategoryType::Expense,
        ),
        (
            "education",
            "Education",
            "📚",
            "#98D8C8",
            CategoryType::Expense,
        ),
        ("salary", "Salary", "💼", "#52C41A", CategoryType::Income),
        (
            "investments",
            "Investments",
            "📈",
            "#1890FF",
            CategoryType::Income,
        ),
        (
            "freelance",
            "Freelance",
            "💻",
            "#722ED1",
            CategoryType::Income,
        ),
        ("tips", "Tips", "💰", "#FA8C16", CategoryType::Income),
        (
            "donations",
            "Donations",
            "❤️",
            "#F5222D",
            CategoryType::Expense,
        ),
        ("other", "Other", "📌", "#8C8C8C", CategoryType::Both),
    ];

    defs.into_iter()
        .map(|(id, name, icon, color, category_type)| Category {
            id: id.into(),
            owner: GUEST_OWNER.into(),
            name: name.into(),
            icon: icon.into(),
            color: color.into(),
            category_type,
            is_custom: false,
            created_at: 0,
            updated_at: 0,
        })
        .collect()
}
