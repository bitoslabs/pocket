//! Shared PocketZap desktop UI built on `egui`/`eframe`.
//!
//! One implementation is reused by every desktop shell (Windows, Linux, and any
//! other native launcher) so the ledger UX stays identical while the Rust core
//! (`pocketzap-ffi`) remains the single source of truth for money math and
//! validation.

#![forbid(unsafe_code)]

mod ai;
mod dictation;
mod i18n;

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{mpsc, Arc, OnceLock, RwLock};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use eframe::egui;
use egui::{Color32, RichText};

use pocketzap_domain::{
    AdjustmentDirection, AssetSubtype, Budget, BudgetHealth, BudgetPeriod, BudgetProgress,
    Category, CategoryType, CurrencyCode, InvestmentAsset, JournalEntry, JournalMood,
    LedgerAccount, RecurringFrequency, RecurringRule, Transaction, TxType,
};
use ai::{default_ai_session_path, AiClient, ChatReply};
use base64::Engine as _;
use dictation::DictationEvent;
use pocketzap_ffi::{
    CategorySpending, CategoryTrend, ContractError, CoreConfig, DashboardSnapshot, JournalFilter,
    PocketZapCore, RecurringStats, SyncStatus, TransactionFilter, TransactionStats,
};

const MS_PER_DAY: i64 = 86_400_000;

const TX_TYPES: [TxType; 6] = [
    TxType::Income,
    TxType::Expense,
    TxType::Transfer,
    TxType::Investment,
    TxType::InvestmentReturn,
    TxType::Adjustment,
];

const ASSET_SUBTYPES: [AssetSubtype; 7] = [
    AssetSubtype::Stock,
    AssetSubtype::Bitcoin,
    AssetSubtype::Crypto,
    AssetSubtype::Fund,
    AssetSubtype::Gold,
    AssetSubtype::Business,
    AssetSubtype::Property,
];

const BUDGET_PERIODS: [BudgetPeriod; 4] = [
    BudgetPeriod::Daily,
    BudgetPeriod::Weekly,
    BudgetPeriod::Monthly,
    BudgetPeriod::Yearly,
];

const RECURRING_FREQUENCIES: [RecurringFrequency; 4] = [
    RecurringFrequency::Daily,
    RecurringFrequency::Weekly,
    RecurringFrequency::Monthly,
    RecurringFrequency::Yearly,
];

const CURRENCIES: [&str; 7] = ["SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"];
const MOODS: [&str; 7] = [
    "none",
    "grateful",
    "peaceful",
    "inspired",
    "energized",
    "reflective",
    "tired",
];

// ---------------------------------------------------------------------------
// Appearance
// ---------------------------------------------------------------------------

const DK_BG: Color32 = Color32::from_rgb(11, 9, 18);
const DK_SURFACE: Color32 = Color32::from_rgb(21, 16, 32);
const DK_SURFACE2: Color32 = Color32::from_rgb(29, 23, 41);
const DK_SURFACE3: Color32 = Color32::from_rgb(37, 31, 53);
const DK_BORDER: Color32 = Color32::from_rgb(42, 35, 64);
const DK_BORDER_SOFT: Color32 = Color32::from_rgb(34, 28, 51);
const DK_TEXT: Color32 = Color32::from_rgb(239, 234, 247);
const DK_TEXT2: Color32 = Color32::from_rgb(185, 176, 204);
const DK_MUTED: Color32 = Color32::from_rgb(125, 115, 150);
const DK_ACCENT: Color32 = Color32::from_rgb(139, 92, 246);
const DK_ZAP: Color32 = Color32::from_rgb(255, 194, 75);
const DK_INCOME: Color32 = Color32::from_rgb(74, 222, 128);
const DK_EXPENSE: Color32 = Color32::from_rgb(248, 113, 113);

const LT_BG: Color32 = Color32::from_rgb(245, 243, 251);
const LT_SURFACE: Color32 = Color32::from_rgb(255, 255, 255);
const LT_SURFACE2: Color32 = Color32::from_rgb(241, 236, 250);
const LT_SURFACE3: Color32 = Color32::from_rgb(230, 221, 245);
const LT_BORDER: Color32 = Color32::from_rgb(217, 208, 236);
const LT_BORDER_SOFT: Color32 = Color32::from_rgb(232, 225, 245);
const LT_TEXT: Color32 = Color32::from_rgb(27, 22, 48);
const LT_TEXT2: Color32 = Color32::from_rgb(75, 66, 101);
const LT_MUTED: Color32 = Color32::from_rgb(133, 124, 158);
const LT_ZAP: Color32 = Color32::from_rgb(245, 158, 11);
const LT_INCOME: Color32 = Color32::from_rgb(34, 197, 94);
const LT_EXPENSE: Color32 = Color32::from_rgb(239, 68, 68);

const PZ_RAINY_HEARTS: &[u8] =
    include_bytes!("../../../shared-resources/fonts/rainyhearts.ttf");

#[derive(Clone, Copy, PartialEq, Eq)]
enum PzMode {
    Dark,
    Light,
}

impl PzMode {
    fn label(self) -> &'static str {
        match self {
            Self::Dark => "Dark",
            Self::Light => "Light",
        }
    }

    fn key(self) -> &'static str {
        match self {
            Self::Dark => "dark",
            Self::Light => "light",
        }
    }

    fn from_key(value: &str) -> Self {
        if value.eq_ignore_ascii_case("light") {
            Self::Light
        } else {
            Self::Dark
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum PzFont {
    System,
    Mono,
    Playful,
}

impl PzFont {
    fn label(self) -> &'static str {
        match self {
            Self::System => "Default",
            Self::Mono => "Mono",
            Self::Playful => "Playful",
        }
    }

    fn key(self) -> &'static str {
        match self {
            Self::System => "system",
            Self::Mono => "mono",
            Self::Playful => "playful",
        }
    }

    fn from_key(value: &str) -> Self {
        match value.to_ascii_lowercase().as_str() {
            "mono" => Self::Mono,
            "playful" | "rainy" | "rainy-hearts" => Self::Playful,
            _ => Self::System,
        }
    }
}

struct PzAccentPreset {
    name: &'static str,
    hex: &'static str,
}

const PZ_ACCENT_PRESETS: [PzAccentPreset; 9] = [
    PzAccentPreset { name: "Violet", hex: "#8B5CF6" },
    PzAccentPreset { name: "Indigo", hex: "#6366F1" },
    PzAccentPreset { name: "Blue", hex: "#3B82F6" },
    PzAccentPreset { name: "Cyan", hex: "#22D3EE" },
    PzAccentPreset { name: "Emerald", hex: "#16A34A" },
    PzAccentPreset { name: "Amber", hex: "#F59E0B" },
    PzAccentPreset { name: "Orange", hex: "#F7931A" },
    PzAccentPreset { name: "Rose", hex: "#F43F5E" },
    PzAccentPreset { name: "Pink", hex: "#EC4899" },
];

#[derive(Clone)]
struct PzAppearance {
    mode: PzMode,
    accent_hex: String,
    font: PzFont,
    compact: bool,
    lang: i18n::PzLang,
}

impl Default for PzAppearance {
    fn default() -> Self {
        Self {
            mode: PzMode::Light,
            accent_hex: "#F7931A".to_string(),
            font: PzFont::System,
            compact: false,
            lang: i18n::PzLang::En,
        }
    }
}

impl PzAppearance {
    fn load(path: Option<&Path>) -> Self {
        let mut appearance = Self::default();
        let Some(path) = path else {
            return appearance;
        };
        let Ok(text) = std::fs::read_to_string(path) else {
            return appearance;
        };
        for line in text.lines() {
            let Some((key, value)) = line.split_once('=') else {
                continue;
            };
            let value = value.trim();
            match key.trim() {
                "mode" => appearance.mode = PzMode::from_key(value),
                "accent" => {
                    if let Some(hex) = normalize_hex(value) {
                        appearance.accent_hex = hex;
                    }
                }
                "font" => appearance.font = PzFont::from_key(value),
                "compact" => {
                    appearance.compact = value == "1" || value.eq_ignore_ascii_case("true");
                }
                "lang" => appearance.lang = i18n::PzLang::from_key(value),
                _ => {}
            }
        }
        appearance
    }

    fn save(&self, path: Option<&Path>) {
        let Some(path) = path else {
            return;
        };
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let text = format!(
            "mode={}\naccent={}\nfont={}\ncompact={}\nlang={}\n",
            self.mode.key(),
            self.accent_hex,
            self.font.key(),
            if self.compact { 1 } else { 0 },
            self.lang.key()
        );
        let _ = std::fs::write(path, text);
    }
}

fn normalize_hex(value: &str) -> Option<String> {
    let trimmed = value.trim().trim_start_matches('#');
    let expanded = if trimmed.len() == 3 {
        trimmed
            .chars()
            .flat_map(|character| [character, character])
            .collect::<String>()
    } else {
        trimmed.to_string()
    };
    if expanded.len() == 6 && expanded.chars().all(|character| character.is_ascii_hexdigit()) {
        Some(format!("#{}", expanded.to_uppercase()))
    } else {
        None
    }
}

fn parse_hex(value: &str) -> Color32 {
    let Some(hex) = normalize_hex(value) else {
        return DK_ACCENT;
    };
    let number = u32::from_str_radix(&hex[1..], 16).unwrap_or(0);
    Color32::from_rgb(
        ((number >> 16) & 0xFF) as u8,
        ((number >> 8) & 0xFF) as u8,
        (number & 0xFF) as u8,
    )
}

fn blend_color(from: Color32, to: Color32, amount: f32) -> Color32 {
    let mix = |a: u8, b: u8| {
        (a as f32 + (b as f32 - a as f32) * amount).clamp(0.0, 255.0) as u8
    };
    Color32::from_rgb(
        mix(from.r(), to.r()),
        mix(from.g(), to.g()),
        mix(from.b(), to.b()),
    )
}

#[derive(Clone, Copy)]
struct PzPalette {
    dark: bool,
    compact: bool,
    bg: Color32,
    surface: Color32,
    surface2: Color32,
    surface3: Color32,
    border: Color32,
    border_soft: Color32,
    text: Color32,
    text2: Color32,
    muted: Color32,
    accent: Color32,
    accent_deep: Color32,
    zap: Color32,
    income: Color32,
    expense: Color32,
}

impl PzPalette {
    fn for_appearance(appearance: &PzAppearance) -> Self {
        let dark = matches!(appearance.mode, PzMode::Dark);
        let accent = parse_hex(&appearance.accent_hex);
        let (bg, surface, surface2, surface3, border, border_soft, text, text2, muted, zap, income, expense) =
            if dark {
                (
                    DK_BG,
                    DK_SURFACE,
                    DK_SURFACE2,
                    DK_SURFACE3,
                    DK_BORDER,
                    DK_BORDER_SOFT,
                    DK_TEXT,
                    DK_TEXT2,
                    DK_MUTED,
                    DK_ZAP,
                    DK_INCOME,
                    DK_EXPENSE,
                )
            } else {
                (
                    LT_BG,
                    LT_SURFACE,
                    LT_SURFACE2,
                    LT_SURFACE3,
                    LT_BORDER,
                    LT_BORDER_SOFT,
                    LT_TEXT,
                    LT_TEXT2,
                    LT_MUTED,
                    LT_ZAP,
                    LT_INCOME,
                    LT_EXPENSE,
                )
            };
        Self {
            dark,
            compact: appearance.compact,
            bg,
            surface,
            surface2,
            surface3,
            border,
            border_soft,
            text,
            text2,
            muted,
            accent,
            accent_deep: blend_color(accent, Color32::BLACK, 0.34),
            zap,
            income,
            expense,
        }
    }
}

static PZ_PALETTE: OnceLock<RwLock<PzPalette>> = OnceLock::new();

fn pz_palette_lock() -> &'static RwLock<PzPalette> {
    PZ_PALETTE.get_or_init(|| RwLock::new(PzPalette::for_appearance(&PzAppearance::default())))
}

fn pz() -> PzPalette {
    *pz_palette_lock()
        .read()
        .unwrap_or_else(|error| error.into_inner())
}

fn set_pz_palette(palette: PzPalette) {
    *pz_palette_lock()
        .write()
        .unwrap_or_else(|error| error.into_inner()) = palette;
}

fn configure_pz_fonts(ctx: &egui::Context, font: PzFont) {
    let mut fonts = egui::FontDefinitions::default();
    if font == PzFont::Playful {
        fonts.font_data.insert(
            "pz_rainy".to_owned(),
            Arc::new(egui::FontData::from_static(PZ_RAINY_HEARTS)),
        );
        fonts
            .families
            .entry(egui::FontFamily::Proportional)
            .or_default()
            .insert(0, "pz_rainy".to_owned());
    }
    ctx.set_fonts(fonts);
}

fn configure_pz_style(ctx: &egui::Context, appearance: &PzAppearance) {
    let palette = PzPalette::for_appearance(appearance);
    set_pz_palette(palette);
    configure_pz_fonts(ctx, appearance.font);

    let mut style = egui::Style::default();
    let mut visuals = if palette.dark {
        egui::Visuals::dark()
    } else {
        egui::Visuals::light()
    };
    visuals.override_text_color = Some(palette.text);
    visuals.panel_fill = palette.bg;
    visuals.window_fill = palette.surface;
    visuals.extreme_bg_color = palette.surface2;
    visuals.faint_bg_color = palette.surface2;
    visuals.hyperlink_color = palette.accent;
    visuals.selection.bg_fill = palette.accent.gamma_multiply(0.45);
    visuals.selection.stroke = egui::Stroke::new(1.0_f32, palette.text);
    visuals.widgets.noninteractive.bg_fill = palette.surface;
    visuals.widgets.noninteractive.weak_bg_fill = palette.surface2;
    visuals.widgets.noninteractive.bg_stroke = egui::Stroke::new(1.0_f32, palette.border_soft);
    visuals.widgets.noninteractive.fg_stroke = egui::Stroke::new(1.0_f32, palette.text2);
    visuals.widgets.inactive.bg_fill = palette.surface2;
    visuals.widgets.inactive.weak_bg_fill = palette.surface2;
    visuals.widgets.inactive.bg_stroke = egui::Stroke::new(1.0_f32, palette.border);
    visuals.widgets.inactive.fg_stroke = egui::Stroke::new(1.0_f32, palette.text);
    visuals.widgets.hovered.bg_fill = palette.surface3;
    visuals.widgets.hovered.weak_bg_fill = palette.surface3;
    visuals.widgets.hovered.bg_stroke = egui::Stroke::new(1.0_f32, palette.accent);
    visuals.widgets.hovered.fg_stroke = egui::Stroke::new(1.0_f32, palette.text);
    visuals.widgets.active.bg_fill = palette.accent;
    visuals.widgets.active.weak_bg_fill = palette.accent;
    visuals.widgets.active.bg_stroke = egui::Stroke::new(1.0_f32, palette.accent);
    visuals.widgets.active.fg_stroke = egui::Stroke::new(1.0_f32, Color32::WHITE);
    visuals.window_corner_radius = egui::CornerRadius::same(18);
    visuals.menu_corner_radius = egui::CornerRadius::same(12);
    style.visuals = visuals;

    let gap = if palette.compact { 6.0 } else { 8.0 };
    style.spacing.item_spacing = egui::vec2(gap, gap);
    style.spacing.button_padding = if palette.compact {
        egui::vec2(10.0, 5.0)
    } else {
        egui::vec2(12.0, 7.0)
    };
    style.spacing.interact_size.y = if palette.compact { 26.0 } else { 30.0 };

    match appearance.font {
        PzFont::System => {}
        PzFont::Mono => {
            for text_style in style.text_styles.values_mut() {
                text_style.family = egui::FontFamily::Monospace;
            }
        }
        PzFont::Playful => {
            for text_style in style.text_styles.values_mut() {
                text_style.family = egui::FontFamily::Proportional;
            }
        }
    }

    ctx.set_style(style);
}

fn pz_gap() -> f32 {
    if pz().compact {
        8.0
    } else {
        12.0
    }
}

fn pz_card_frame() -> egui::Frame {
    let palette = pz();
    let padding = if palette.compact { 12 } else { 16 };
    egui::Frame::NONE
        .fill(palette.surface)
        .stroke(egui::Stroke::new(1.0_f32, palette.border_soft))
        .corner_radius(egui::CornerRadius::same(18))
        .inner_margin(egui::Margin::same(padding))
}

fn pz_chip(ui: &mut egui::Ui, text: &str, fg: Color32, bg: Color32) {
    let galley = ui
        .painter()
        .layout_no_wrap(text.to_owned(), egui::FontId::proportional(11.0), fg);
    let size = galley.size() + egui::vec2(16.0, 6.0);
    let (rect, _) = ui.allocate_exact_size(size, egui::Sense::hover());
    ui.painter()
        .rect_filled(rect, egui::CornerRadius::same(10), bg);
    ui.painter()
        .galley(rect.min + egui::vec2(8.0, 3.0), galley, fg);
}

fn pz_badge(ui: &mut egui::Ui, text: &str, color: Color32) {
    egui::Frame::NONE
        .fill(color.gamma_multiply(0.16))
        .stroke(egui::Stroke::new(1.0_f32, color.gamma_multiply(0.35)))
        .corner_radius(egui::CornerRadius::same(10))
        .inner_margin(egui::Margin::symmetric(10, 6))
        .show(ui, |ui| {
            ui.label(RichText::new(text).size(12.0).color(pz().text));
        });
}

fn pz_section(ui: &mut egui::Ui, eyebrow: &str, title: &str, subtitle: Option<&str>) {
    let palette = pz();
    ui.label(
        RichText::new(eyebrow.to_uppercase())
            .size(10.0)
            .strong()
            .color(palette.accent),
    );
    ui.label(RichText::new(title).size(18.0).strong().color(palette.text));
    if let Some(subtitle) = subtitle {
        ui.label(RichText::new(subtitle).size(11.0).color(palette.muted));
    }
}

fn pz_stat(ui: &mut egui::Ui, label: &str, value: f64, color: Color32) {
    pz_stat_fiat(ui, label, value, None, color);
}

fn pz_stat_fiat(
    ui: &mut egui::Ui,
    label: &str,
    value: f64,
    fiat: Option<&str>,
    color: Color32,
) {
    let palette = pz();
    egui::Frame::NONE
        .fill(palette.surface2)
        .stroke(egui::Stroke::new(1.0_f32, color.gamma_multiply(0.18)))
        .corner_radius(egui::CornerRadius::same(10))
        .inner_margin(egui::Margin::same(if palette.compact { 8 } else { 10 }))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.label(
                RichText::new(label.to_uppercase())
                    .size(9.5)
                    .color(palette.muted),
            );
            ui.label(RichText::new(fmt_num(value)).size(16.0).strong().color(color));
            if let Some(fiat) = fiat {
                ui.label(RichText::new(fiat).size(10.0).color(palette.muted));
            }
        });
}

fn pz_donut(ui: &mut egui::Ui, slices: &[(String, Color32, f64)], total: f64) {
    let palette = pz();
    let radius = 58.0;
    let inner = 34.0;
    let (rect, _) = ui.allocate_exact_size(egui::vec2(132.0, 132.0), egui::Sense::hover());
    let center = rect.center();
    let mut mesh = egui::Mesh::default();
    let mut angle = -std::f32::consts::FRAC_PI_2;
    for (_, color, amount) in slices {
        let sweep = if total > 0.0 {
            (*amount / total) as f32 * std::f32::consts::TAU
        } else {
            0.0
        };
        if sweep <= 0.0 {
            continue;
        }
        let steps = ((sweep / 0.12).ceil() as usize).max(2);
        for step in 0..steps {
            let a0 = angle + sweep * step as f32 / steps as f32;
            let a1 = angle + sweep * (step + 1) as f32 / steps as f32;
            let outer0 = center + egui::vec2(a0.cos(), a0.sin()) * radius;
            let outer1 = center + egui::vec2(a1.cos(), a1.sin()) * radius;
            let inner1 = center + egui::vec2(a1.cos(), a1.sin()) * inner;
            let inner0 = center + egui::vec2(a0.cos(), a0.sin()) * inner;
            let base = mesh.vertices.len() as u32;
            for pos in [outer0, outer1, inner1, inner0] {
                mesh.vertices.push(egui::epaint::Vertex {
                    pos,
                    uv: egui::epaint::WHITE_UV,
                    color: *color,
                });
            }
            mesh.add_triangle(base, base + 1, base + 2);
            mesh.add_triangle(base, base + 2, base + 3);
        }
        angle += sweep;
    }
    ui.painter().add(egui::Shape::mesh(mesh));
    ui.painter().text(
        center + egui::vec2(0.0, -5.0),
        egui::Align2::CENTER_CENTER,
        fmt_num(total),
        egui::FontId::proportional(18.0),
        palette.text,
    );
    ui.painter().text(
        center + egui::vec2(0.0, 12.0),
        egui::Align2::CENTER_CENTER,
        "SPENT",
        egui::FontId::proportional(9.0),
        palette.muted,
    );
}

fn pz_unit_button(ui: &mut egui::Ui, label: &str, active: bool) -> egui::Response {
    let palette = pz();
    let text = RichText::new(label)
        .size(10.5)
        .strong()
        .color(if active { Color32::WHITE } else { palette.muted });
    ui.add(
        egui::Button::new(text)
            .fill(if active { palette.accent } else { Color32::TRANSPARENT })
            .stroke(egui::Stroke::NONE)
            .corner_radius(egui::CornerRadius::same(9))
            .min_size(egui::vec2(0.0, 22.0)),
    )
}

fn pz_quick_action(ui: &mut egui::Ui, label: &str, color: Color32) -> bool {
    let height = if pz().compact { 30.0 } else { 34.0 };
    ui.add(
        egui::Button::new(RichText::new(label).size(12.0).strong().color(color))
            .fill(color.gamma_multiply(0.12))
            .stroke(egui::Stroke::new(1.0_f32, color.gamma_multiply(0.35)))
            .corner_radius(egui::CornerRadius::same(10))
            .min_size(egui::vec2(104.0, height)),
    )
    .clicked()
}

fn pz_nav_item(ui: &mut egui::Ui, label: &str, selected: bool, index: usize) -> egui::Response {
    let palette = pz();
    let height = if palette.compact { 30.0 } else { 34.0 };
    let (rect, response) =
        ui.allocate_exact_size(egui::vec2(ui.available_width(), height), egui::Sense::click());
    let hovered = response.hovered();
    let background = if selected {
        palette.accent.gamma_multiply(0.18)
    } else if hovered {
        palette.surface2
    } else {
        Color32::TRANSPARENT
    };
    ui.painter()
        .rect_filled(rect, egui::CornerRadius::same(9), background);
    if selected {
        let bar = egui::Rect::from_min_size(
            rect.left_top() + egui::vec2(0.0, 8.0),
            egui::vec2(3.0, 18.0),
        );
        ui.painter()
            .rect_filled(bar, egui::CornerRadius::same(2), palette.accent);
    }
    let color = if selected || hovered {
        palette.text
    } else {
        palette.text2
    };
    ui.painter().text(
        rect.left_center() + egui::vec2(14.0, 0.0),
        egui::Align2::LEFT_CENTER,
        label,
        egui::FontId::proportional(13.0),
        color,
    );
    ui.painter().text(
        rect.right_center() - egui::vec2(10.0, 0.0),
        egui::Align2::RIGHT_CENTER,
        index.to_string(),
        egui::FontId::proportional(10.0),
        palette.muted,
    );
    response.on_hover_cursor(egui::CursorIcon::PointingHand)
}

fn tx_type_color(tx_type: TxType) -> Color32 {
    let palette = pz();
    match tx_type {
        TxType::Income | TxType::InvestmentReturn => palette.income,
        TxType::Expense | TxType::Investment => palette.expense,
        TxType::Transfer | TxType::Adjustment => palette.text2,
    }
}

fn fmt_signed_amount(tx: &Transaction) -> String {
    let sign = match tx.tx_type {
        TxType::Income | TxType::InvestmentReturn => "+",
        TxType::Expense | TxType::Investment => "-",
        _ => "",
    };
    format!("{sign}{} {}", fmt_num(tx.amount), tx.unit.code())
}

fn parse_hex_color(hex: &str) -> Color32 {
    parse_hex(hex)
}

const SPLASH_DURATION: Duration = Duration::from_millis(1_600);
const BRAND_ICON_RGBA: &[u8] = include_bytes!("../assets/pz_icon_256.rgba");
const SPLASH_BODY_RGBA: &[u8] = include_bytes!("../assets/pz_splash_body_256.rgba");
const SPLASH_FRAME_RGBA: &[u8] = include_bytes!("../assets/pz_splash_frame_256.rgba");
const BRAND_ICON_SIZE: usize = 256;

// ---------------------------------------------------------------------------
// Time helpers (UTC, dependency-free)
// ---------------------------------------------------------------------------

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn civil_from_days(days: i64) -> (i64, u32, u32) {
    let z = days + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (if m <= 2 { y + 1 } else { y }, m, d)
}

fn days_from_civil(year: i64, month: u32, day: u32) -> i64 {
    let y = if month <= 2 { year - 1 } else { year };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = y - era * 400;
    let mp = if month > 2 { month - 3 } else { month + 9 } as i64;
    let doy = (153 * mp + 2) / 5 + day as i64 - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + doe - 719_468
}

fn format_ms(ms: i64) -> String {
    if ms <= 0 {
        return "—".to_string();
    }
    let day = ms.div_euclid(MS_PER_DAY);
    let rem = ms.rem_euclid(MS_PER_DAY);
    let (y, m, d) = civil_from_days(day);
    let hour = rem / 3_600_000;
    let minute = (rem % 3_600_000) / 60_000;
    format!("{y:04}-{m:02}-{d:02} {hour:02}:{minute:02}")
}

fn format_date(ms: i64) -> String {
    if ms <= 0 {
        return today_text();
    }
    let (y, m, d) = civil_from_days(ms.div_euclid(MS_PER_DAY));
    format!("{y:04}-{m:02}-{d:02}")
}

/// ISO-8601 timestamps from the AI service render as their date part.
fn api_date_label(iso: &str) -> String {
    iso.get(0..10).unwrap_or(iso).to_string()
}

fn format_secs(secs: i64) -> String {
    if secs <= 0 {
        "—".to_string()
    } else {
        format_ms(secs.saturating_mul(1000))
    }
}

fn today_text() -> String {
    format_date(now_ms())
}

fn parse_date_ms(text: &str) -> Option<i64> {
    let trimmed = text.trim();
    if trimmed.is_empty() {
        return None;
    }
    let mut parts = trimmed.split('-');
    let year: i64 = parts.next()?.trim().parse().ok()?;
    let month: u32 = parts.next()?.trim().parse().ok()?;
    let day: u32 = parts.next()?.trim().parse().ok()?;
    if parts.next().is_some() || !(1..=12).contains(&month) || !(1..=31).contains(&day) {
        return None;
    }
    Some(days_from_civil(year, month, day) * MS_PER_DAY)
}

fn month_bounds(at_ms: i64) -> (i64, i64) {
    let day = at_ms.div_euclid(MS_PER_DAY);
    let (year, month, _) = civil_from_days(day);
    let start = days_from_civil(year, month, 1) * MS_PER_DAY;
    let (next_year, next_month) = if month == 12 {
        (year + 1, 1)
    } else {
        (year, month + 1)
    };
    let end = days_from_civil(next_year, next_month, 1) * MS_PER_DAY;
    (start, end)
}

fn shift_month(anchor_ms: i64, delta: i32) -> i64 {
    let day = anchor_ms.div_euclid(MS_PER_DAY);
    let (year, month, _) = civil_from_days(day);
    let mut year = year;
    let mut month = month as i32 + delta;
    while month < 1 {
        month += 12;
        year -= 1;
    }
    while month > 12 {
        month -= 12;
        year += 1;
    }
    days_from_civil(year, month as u32, 1) * MS_PER_DAY
}

fn month_label(anchor_ms: i64) -> String {
    let day = anchor_ms.div_euclid(MS_PER_DAY);
    let (year, month, _) = civil_from_days(day);
    const MONTHS: [&str; 12] = [
        "January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December",
    ];
    format!("{} {}", MONTHS[(month - 1) as usize], year)
}

// ---------------------------------------------------------------------------
// Small formatting helpers
// ---------------------------------------------------------------------------

fn fmt_num(value: f64) -> String {
    if !value.is_finite() {
        return "0".to_string();
    }
    if value.fract().abs() < f64::EPSILON {
        format!("{value:.0}")
    } else {
        format!("{value}")
    }
}

fn fmt_fiat(value: f64, currency: &str) -> String {
    if !value.is_finite() {
        return "0".to_string();
    }
    let decimals = match currency.trim().to_uppercase().as_str() {
        "LAK" | "JPY" | "VND" | "KHR" | "IDR" | "CLP" | "ISK" | "HUF" => 0,
        _ => 2,
    };
    format!("{:.*}", decimals, value)
}

fn nonempty(value: &str) -> Option<String> {
    let trimmed = value.trim();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed.to_string())
    }
}

fn tx_type_label(tx_type: TxType) -> &'static str {
    match tx_type {
        TxType::Income => "income",
        TxType::Expense => "expense",
        TxType::Transfer => "transfer",
        TxType::Investment => "investment",
        TxType::InvestmentReturn => "investment_return",
        TxType::Adjustment => "adjustment",
    }
}

fn asset_subtype_label(subtype: AssetSubtype) -> &'static str {
    match subtype {
        AssetSubtype::Stock => "stock",
        AssetSubtype::Bitcoin => "bitcoin",
        AssetSubtype::Crypto => "crypto",
        AssetSubtype::Fund => "fund",
        AssetSubtype::Gold => "gold",
        AssetSubtype::Business => "business",
        AssetSubtype::Property => "property",
    }
}

fn budget_period_label(period: BudgetPeriod) -> &'static str {
    match period {
        BudgetPeriod::Daily => "daily",
        BudgetPeriod::Weekly => "weekly",
        BudgetPeriod::Monthly => "monthly",
        BudgetPeriod::Yearly => "yearly",
    }
}

fn frequency_label(frequency: RecurringFrequency) -> &'static str {
    match frequency {
        RecurringFrequency::Daily => "daily",
        RecurringFrequency::Weekly => "weekly",
        RecurringFrequency::Monthly => "monthly",
        RecurringFrequency::Yearly => "yearly",
    }
}

fn health_label(health: BudgetHealth) -> &'static str {
    match health {
        BudgetHealth::OnTrack => "on track",
        BudgetHealth::Warning => "warning",
        BudgetHealth::Danger => "danger",
        BudgetHealth::OverBudget => "over budget",
    }
}

fn health_color(health: BudgetHealth) -> Color32 {
    match health {
        BudgetHealth::OnTrack => Color32::from_rgb(76, 175, 80),
        BudgetHealth::Warning => Color32::from_rgb(255, 193, 7),
        BudgetHealth::Danger => Color32::from_rgb(255, 112, 67),
        BudgetHealth::OverBudget => Color32::from_rgb(229, 57, 53),
    }
}

fn account_label(accounts: &[LedgerAccount], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    accounts
        .iter()
        .find(|a| a.id == id)
        .map(|a| format!("{} ({})", a.name, a.currency.code()))
        .unwrap_or_else(|| id.to_string())
}

fn parse_category_type(raw: &str) -> CategoryType {
    match raw.trim().to_lowercase().as_str() {
        "income" => CategoryType::Income,
        "both" => CategoryType::Both,
        _ => CategoryType::Expense,
    }
}

fn category_label(categories: &[Category], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    categories
        .iter()
        .find(|c| c.id == id)
        .map(|c| format!("{} {}", c.icon, c.name))
        .unwrap_or_else(|| id.to_string())
}

fn asset_label(assets: &[InvestmentAsset], id: &str) -> String {
    if id.is_empty() {
        return "—".to_string();
    }
    assets
        .iter()
        .find(|a| a.id == id)
        .map(|a| {
            if a.symbol.is_empty() {
                a.name.clone()
            } else {
                format!("{} ({})", a.name, a.symbol)
            }
        })
        .unwrap_or_else(|| id.to_string())
}

fn parse_mood(raw: &str) -> Option<JournalMood> {
    match raw.trim().to_lowercase().as_str() {
        "" | "none" => None,
        "great" => Some(JournalMood::Great),
        "good" => Some(JournalMood::Good),
        "neutral" => Some(JournalMood::Neutral),
        "stressed" => Some(JournalMood::Stressed),
        "reflective" => Some(JournalMood::Reflective),
        other => Some(JournalMood::Custom(other.to_string())),
    }
}

fn journal_title_from_text(text: &str) -> String {
    text.lines()
        .map(str::trim)
        .find(|line| !line.is_empty())
        .map(|line| line.chars().take(60).collect())
        .unwrap_or_default()
}

fn mood_label(mood: &JournalMood) -> String {
    match mood {
        JournalMood::Great => "Great".to_string(),
        JournalMood::Good => "Good".to_string(),
        JournalMood::Neutral => "Neutral".to_string(),
        JournalMood::Stressed => "Stressed".to_string(),
        JournalMood::Reflective => "Reflective".to_string(),
        JournalMood::Custom(value) => {
            let mut chars = value.chars();
            match chars.next() {
                Some(first) => first.to_uppercase().collect::<String>() + chars.as_str(),
                None => String::new(),
            }
        }
    }
}

#[derive(Clone, Copy)]
enum DeleteKind {
    Transaction,
    Journal,
    Budget,
    Recurring,
    Account,
    Asset,
    Category,
}

impl DeleteKind {
    fn noun(self) -> &'static str {
        match self {
            DeleteKind::Transaction => "transaction",
            DeleteKind::Journal => "journal entry",
            DeleteKind::Budget => "budget",
            DeleteKind::Recurring => "recurring rule",
            DeleteKind::Account => "account",
            DeleteKind::Asset => "asset",
            DeleteKind::Category => "category",
        }
    }
}

struct PendingDelete {
    kind: DeleteKind,
    id: String,
}

// ---------------------------------------------------------------------------
// UI state
// ---------------------------------------------------------------------------

#[derive(Clone, Copy, PartialEq, Eq)]
enum Tab {
    Dashboard,
    Transactions,
    Journal,
    Budgets,
    Recurring,
    Assistant,
    Settings,
}

impl Tab {
    const ALL: [Tab; 7] = [
        Tab::Dashboard,
        Tab::Transactions,
        Tab::Journal,
        Tab::Budgets,
        Tab::Recurring,
        Tab::Assistant,
        Tab::Settings,
    ];

    fn label(self, lang: i18n::PzLang) -> String {
        match self {
            Tab::Dashboard => i18n::t(lang, "nav.home"),
            Tab::Transactions => i18n::t(lang, "nav.ledger"),
            Tab::Journal => i18n::t(lang, "nav.journal"),
            Tab::Budgets => i18n::t(lang, "nav.goals"),
            Tab::Recurring => "Recurring".to_string(),
            Tab::Assistant => i18n::t(lang, "nav.assistant"),
            Tab::Settings => i18n::t(lang, "nav.profile"),
        }
    }
}

#[derive(Clone)]
struct TxForm {
    editing_id: Option<String>,
    tx_type: TxType,
    amount: String,
    unit: String,
    date: String,
    description: String,
    category: String,
    account_id: String,
    from_account_id: String,
    to_account_id: String,
    asset_id: String,
    asset_quantity: String,
    direction_in: bool,
    created_at: i64,
}

impl Default for TxForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            tx_type: TxType::Expense,
            amount: String::new(),
            unit: "SATS".to_string(),
            date: today_text(),
            description: String::new(),
            category: String::new(),
            account_id: String::new(),
            from_account_id: String::new(),
            to_account_id: String::new(),
            asset_id: String::new(),
            asset_quantity: String::new(),
            direction_in: true,
            created_at: 0,
        }
    }
}

#[derive(Clone, Default)]
struct QuickAccountForm {
    name: String,
    currency: String,
    opening_balance: String,
}

#[derive(Clone)]
struct QuickAssetForm {
    name: String,
    subtype: AssetSubtype,
    symbol: String,
}

impl Default for QuickAssetForm {
    fn default() -> Self {
        Self {
            name: String::new(),
            subtype: AssetSubtype::Bitcoin,
            symbol: String::new(),
        }
    }
}

#[derive(Clone, Default)]
struct AccountForm {
    editing_id: Option<String>,
    name: String,
    currency: String,
    opening_balance: String,
    is_default: bool,
    created_at: i64,
}

#[derive(Clone)]
struct AssetForm {
    editing_id: Option<String>,
    name: String,
    subtype: AssetSubtype,
    symbol: String,
    created_at: i64,
}

impl Default for AssetForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            subtype: AssetSubtype::Bitcoin,
            symbol: String::new(),
            created_at: 0,
        }
    }
}

#[derive(Clone, Default)]
struct JournalForm {
    editing_id: Option<String>,
    title: String,
    text: String,
    tags: String,
    mood: String,
    created_at: i64,
}

#[derive(Clone)]
struct BudgetForm {
    editing_id: Option<String>,
    name: String,
    category_id: String,
    amount: String,
    period: BudgetPeriod,
    alert_threshold: String,
    rollover: bool,
    is_active: bool,
    start_date: String,
    end_date: String,
    created_at: i64,
}

impl Default for BudgetForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            category_id: String::new(),
            amount: String::new(),
            period: BudgetPeriod::Monthly,
            alert_threshold: "0.7".to_string(),
            rollover: false,
            is_active: true,
            start_date: today_text(),
            end_date: String::new(),
            created_at: 0,
        }
    }
}

#[derive(Clone)]
struct RecurringForm {
    editing_id: Option<String>,
    name: String,
    description: String,
    amount: String,
    tx_type: TxType,
    category_id: String,
    frequency: RecurringFrequency,
    interval: String,
    start_date: String,
    end_date: String,
    count: String,
    is_active: bool,
    generated_count: u32,
    last_generated: Option<i64>,
    next_due: i64,
    created_at: i64,
}

impl Default for RecurringForm {
    fn default() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            description: String::new(),
            amount: String::new(),
            tx_type: TxType::Expense,
            category_id: String::new(),
            frequency: RecurringFrequency::Monthly,
            interval: "1".to_string(),
            start_date: today_text(),
            end_date: String::new(),
            count: String::new(),
            is_active: true,
            generated_count: 0,
            last_generated: None,
            next_due: 0,
            created_at: 0,
        }
    }
}

#[derive(Clone)]
struct RateRow {
    currency: String,
    btc_rate: f64,
    btc_usd: f64,
    updated_at_ms: i64,
}

#[derive(Clone)]
enum AiRole {
    User,
    Assistant,
    Tool,
    Proposal,
}

#[derive(Clone)]
struct AiDraft {
    amount: String,
    currency: String,
    category: Option<String>,
    note: Option<String>,
}

#[derive(Clone)]
struct AiAttachment {
    name: String,
    data_url: String,
}

#[derive(Clone)]
struct AiUiMessage {
    role: AiRole,
    text: String,
    tool_name: Option<String>,
    image_name: Option<String>,
    draft: Option<AiDraft>,
    streaming: bool,
    saved: bool,
}

enum AiEvent {
    Delta(String),
    Done(ChatReply),
    Error(String),
    TopupStatus(String),
    Balance(String),
}

fn ai_tool_label(name: Option<&str>) -> &'static str {
    match name {
        Some("get_monthly_budget_status") => "Checking budgets…",
        Some("get_spending_by_category") => "Adding up spending…",
        Some("get_zap_summary") => "Counting zaps…",
        Some("search_journal_notes") => "Searching private notes…",
        Some("propose_transaction") => "Preparing a transaction draft…",
        _ => "Reading local data…",
    }
}

fn ai_snippet(text: &str, max: usize) -> String {
    let cleaned = text.replace('\n', " ");
    let trimmed = cleaned.trim();
    if trimmed.chars().count() > max {
        format!("{}…", trimmed.chars().take(max).collect::<String>())
    } else {
        trimmed.to_string()
    }
}

struct AutoSyncOutcome {
    merged: usize,
}

struct DesktopApp {
    core: Arc<PocketZapCore>,
    db_label: String,
    style_applied: bool,
    appearance: PzAppearance,
    appearance_path: Option<PathBuf>,
    accent_input: String,
    tab: Tab,
    error: String,
    status: String,

    accounts: Vec<LedgerAccount>,
    assets: Vec<InvestmentAsset>,
    categories: Vec<Category>,
    transactions: Vec<Transaction>,
    journal: Vec<JournalEntry>,
    journal_tags: Vec<(String, usize)>,
    budgets: Vec<Budget>,
    budget_progress: Vec<BudgetProgress>,
    budget_alerts: Vec<BudgetProgress>,
    recurring: Vec<RecurringRule>,
    upcoming: Vec<RecurringRule>,
    recurring_stats: Option<RecurringStats>,
    dashboard: Option<DashboardSnapshot>,
    stats: Option<TransactionStats>,
    spending: Vec<CategorySpending>,
    spending_trend: Option<CategoryTrend>,
    sync: Option<SyncStatus>,
    relays: Vec<String>,
    relay_statuses: Vec<(String, bool, String)>,
    rates: Vec<RateRow>,
    account_info: Option<serde_json::Value>,

    tx_filter_type: String,
    tx_filter_category: String,
    journal_search: String,
    journal_tag: String,

    tx_form: TxForm,
    quick_account: QuickAccountForm,
    quick_asset: QuickAssetForm,
    account_form: AccountForm,
    asset_form: AssetForm,
    journal_form: JournalForm,
    budget_form: BudgetForm,
    recurring_form: RecurringForm,

    import_secret: String,
    import_claim_guest: bool,
    new_relay: String,
    price_currency: String,
    tx_display_unit: String,
    tx_month: i64,
    generated_nsec: Option<String>,
    generated_nsec_revealed: bool,
    sync_report: String,
    backup_text: String,
    restore_text: String,
    new_category_name: String,
    new_category_icon: String,
    new_category_color: String,
    new_category_type: String,
    pending_delete: Option<PendingDelete>,
    pending_erase: bool,
    id_seq: u64,
    splash_started: Instant,
    show_splash: bool,
    splash_body_texture: Option<egui::TextureHandle>,
    splash_frame_texture: Option<egui::TextureHandle>,

    ai_client: AiClient,
    ai_messages: Vec<AiUiMessage>,
    ai_history: Vec<serde_json::Value>,
    ai_input: String,
    ai_busy: bool,
    ai_connected: bool,
    ai_balance: Option<String>,
    ai_packs: Vec<serde_json::Value>,
    ai_gifts: Vec<serde_json::Value>,
    ai_claiming_gift: Option<String>,
    ai_gift_notice: Option<String>,
    ai_show_topup: bool,
    ai_topup_order_id: Option<String>,
    ai_invoice: Option<String>,
    ai_topup_status: Option<String>,
    ai_topup_pack: Option<(String, String, String)>,
    ai_topup_cancel: Arc<AtomicBool>,
    ai_invoice_copied_until: Option<Instant>,
    ai_error: Option<String>,
    ai_rx: Option<mpsc::Receiver<AiEvent>>,
    ai_topup_rx: Option<mpsc::Receiver<AiEvent>>,
    ai_cancel: Arc<AtomicBool>,
    ai_attachment: Option<AiAttachment>,
    ai_dictation_rx: Option<mpsc::Receiver<DictationEvent>>,
    ai_dictation_stop: Arc<AtomicBool>,
    ai_recording: bool,
    ai_transcribing: bool,
    ai_dictation_status: Option<String>,
    auto_sync_due: Option<Instant>,
    auto_sync_in_flight: bool,
    auto_sync_rx: Option<mpsc::Receiver<AutoSyncOutcome>>,
    api_keys: Vec<ai::ApiKeyInfo>,
    api_key_apps: Vec<ai::ApiKeyApp>,
    api_keys_loaded: bool,
    api_key_error: Option<String>,
    new_api_key_name: String,
    new_api_key_app: String,
    new_api_key_expiry_days: u32,
    created_api_key: Option<ai::CreatedApiKey>,
    created_api_key_revealed: bool,
    pending_revoke_api_key: Option<String>,
}

impl DesktopApp {
    fn new(core: PocketZapCore, db_label: String) -> Self {
        let appearance_path = default_appearance_path();
        let appearance = PzAppearance::load(appearance_path.as_deref());
        let accent_input = appearance.accent_hex.clone();
        let ai_client = AiClient::new(default_ai_session_path());
        let ai_connected = ai_client.has_session();
        let mut app = Self {
            core: Arc::new(core),
            db_label,
            style_applied: false,
            appearance,
            appearance_path,
            accent_input,
            tab: Tab::Dashboard,
            error: String::new(),
            status: "Ready".to_string(),
            accounts: Vec::new(),
            assets: Vec::new(),
            categories: Vec::new(),
            transactions: Vec::new(),
            journal: Vec::new(),
            journal_tags: Vec::new(),
            budgets: Vec::new(),
            budget_progress: Vec::new(),
            budget_alerts: Vec::new(),
            recurring: Vec::new(),
            upcoming: Vec::new(),
            recurring_stats: None,
            dashboard: None,
            stats: None,
            spending: Vec::new(),
            spending_trend: None,
            sync: None,
            relays: Vec::new(),
            relay_statuses: Vec::new(),
            rates: Vec::new(),
            account_info: None,
            tx_filter_type: "all".to_string(),
            tx_filter_category: String::new(),
            journal_search: String::new(),
            journal_tag: String::new(),
            tx_form: TxForm::default(),
            quick_account: QuickAccountForm {
                currency: "SATS".to_string(),
                ..QuickAccountForm::default()
            },
            quick_asset: QuickAssetForm::default(),
            account_form: AccountForm::default(),
            asset_form: AssetForm::default(),
            journal_form: JournalForm::default(),
            budget_form: BudgetForm::default(),
            recurring_form: RecurringForm::default(),
            import_secret: String::new(),
            import_claim_guest: true,
            new_relay: String::new(),
            price_currency: "USD".to_string(),
            tx_display_unit: "sats".to_string(),
            tx_month: month_bounds(now_ms()).0,
            generated_nsec: None,
            generated_nsec_revealed: false,
            sync_report: String::new(),
            backup_text: String::new(),
            restore_text: String::new(),
            new_category_name: String::new(),
            new_category_icon: "🏷️".to_string(),
            new_category_color: "#8C8C8C".to_string(),
            new_category_type: "expense".to_string(),
            pending_delete: None,
            pending_erase: false,
            id_seq: 0,
            splash_started: Instant::now(),
            show_splash: true,
            splash_body_texture: None,
            splash_frame_texture: None,
            ai_client,
            ai_messages: Vec::new(),
            ai_history: Vec::new(),
            ai_input: String::new(),
            ai_busy: false,
            ai_connected,
            ai_balance: None,
            ai_packs: Vec::new(),
            ai_gifts: Vec::new(),
            ai_claiming_gift: None,
            ai_gift_notice: None,
            ai_show_topup: false,
            ai_topup_order_id: None,
            ai_invoice: None,
            ai_topup_status: None,
            ai_topup_pack: None,
            ai_topup_cancel: Arc::new(AtomicBool::new(false)),
            ai_invoice_copied_until: None,
            ai_error: None,
            ai_rx: None,
            ai_topup_rx: None,
            ai_cancel: Arc::new(AtomicBool::new(false)),
            ai_attachment: None,
            ai_dictation_rx: None,
            ai_dictation_stop: Arc::new(AtomicBool::new(false)),
            ai_recording: false,
            ai_transcribing: false,
            ai_dictation_status: None,
            api_keys: Vec::new(),
            api_key_apps: Vec::new(),
            api_keys_loaded: false,
            api_key_error: None,
            new_api_key_name: String::new(),
            new_api_key_app: "cli".to_string(),
            new_api_key_expiry_days: 90,
            created_api_key: None,
            created_api_key_revealed: false,
            pending_revoke_api_key: None,
            auto_sync_due: None,
            auto_sync_in_flight: false,
            auto_sync_rx: None,
        };
        app.refresh_all();
        if app.sync.as_ref().is_some_and(|s| s.authenticated) {
            app.trigger_auth_sync();
        }
        app
    }

    fn schedule_auto_flush(&mut self) {
        if !self.sync.as_ref().is_some_and(|s| s.authenticated) {
            return;
        }
        self.auto_sync_due = Some(Instant::now() + Duration::from_millis(800));
    }

    fn trigger_auth_sync(&mut self) {
        if !self.sync.as_ref().is_some_and(|s| s.authenticated) {
            return;
        }
        self.auto_sync_due = None;
        self.auto_sync_in_flight = true;
        let core = Arc::clone(&self.core);
        let (tx, rx) = mpsc::channel();
        self.auto_sync_rx = Some(rx);
        std::thread::spawn(move || {
            let _ = core.sync_flush(now_ms());
            let merged = core.sync_pull(now_ms()).map(|r| r.merged).unwrap_or(0);
            let _ = tx.send(AutoSyncOutcome { merged });
        });
    }

    fn cancel_auto_sync(&mut self) {
        self.auto_sync_due = None;
        self.auto_sync_in_flight = false;
        self.auto_sync_rx = None;
    }

    fn pump_auto_sync(&mut self, ctx: &egui::Context) {
        if let Some(rx) = &self.auto_sync_rx {
            match rx.try_recv() {
                Ok(outcome) => {
                    self.auto_sync_rx = None;
                    self.auto_sync_in_flight = false;
                    if outcome.merged > 0 {
                        self.refresh_all();
                    } else {
                        self.refresh_sync();
                        self.refresh_dashboard();
                    }
                    ctx.request_repaint();
                }
                Err(mpsc::TryRecvError::Disconnected) => {
                    self.auto_sync_rx = None;
                    self.auto_sync_in_flight = false;
                }
                Err(mpsc::TryRecvError::Empty) => {
                    ctx.request_repaint_after(Duration::from_millis(200));
                }
            }
        }

        if !self.auto_sync_in_flight {
            if let Some(due) = self.auto_sync_due {
                let now = Instant::now();
                if now >= due {
                    self.auto_sync_due = None;
                    self.auto_sync_in_flight = true;
                    let core = Arc::clone(&self.core);
                    let (tx, rx) = mpsc::channel();
                    self.auto_sync_rx = Some(rx);
                    std::thread::spawn(move || {
                        let _ = core.sync_flush(now_ms());
                        let _ = tx.send(AutoSyncOutcome { merged: 0 });
                    });
                    ctx.request_repaint_after(Duration::from_millis(200));
                } else {
                    ctx.request_repaint_after(due.saturating_duration_since(now));
                }
            }
        }
    }

    // -- Shared helpers ----------------------------------------------------

    fn capture<T>(&mut self, result: Result<T, ContractError>) -> Option<T> {
        match result {
            Ok(value) => Some(value),
            Err(error) => {
                self.error = error.to_string();
                None
            }
        }
    }

    fn set_ok(&mut self, message: impl Into<String>) {
        self.status = message.into();
        self.error.clear();
    }

    fn apply_appearance(&mut self, ctx: &egui::Context) {
        self.appearance.save(self.appearance_path.as_deref());
        self.accent_input = self.appearance.accent_hex.clone();
        self.style_applied = false;
        ctx.request_repaint();
    }

    fn next_id(&mut self, prefix: &str) -> String {
        self.id_seq = self.id_seq.wrapping_add(1);
        format!("{prefix}_{}_{}", now_ms(), self.id_seq)
    }

    fn request_delete(&mut self, kind: DeleteKind, id: String) {
        self.pending_delete = Some(PendingDelete { kind, id });
    }

    fn confirm_pending_delete(&mut self) {
        let Some(pending) = self.pending_delete.take() else {
            return;
        };
        let now = now_ms();
        let result = match pending.kind {
            DeleteKind::Transaction => self.core.delete_transaction(&pending.id, now),
            DeleteKind::Journal => self.core.delete_journal(&pending.id, now),
            DeleteKind::Budget => self.core.delete_budget(&pending.id, now),
            DeleteKind::Recurring => self.core.delete_recurring(&pending.id, now),
            DeleteKind::Account => self.core.delete_account(&pending.id, now),
            DeleteKind::Asset => self.core.delete_asset(&pending.id, now),
            DeleteKind::Category => self.core.delete_category(&pending.id, now),
        };
        match result {
            Ok(()) => {
                self.set_ok(format!("Deleted {}", pending.kind.noun()));
                match pending.kind {
                    DeleteKind::Transaction => {
                        self.refresh_transactions();
                        self.refresh_dashboard();
                    }
                    DeleteKind::Journal => self.refresh_journal(),
                    DeleteKind::Budget => {
                        self.refresh_budgets();
                        self.refresh_dashboard();
                    }
                    DeleteKind::Recurring => self.refresh_recurring(),
                    DeleteKind::Account => {
                        self.refresh_accounts();
                        self.refresh_dashboard();
                    }
                    DeleteKind::Asset => self.refresh_assets(),
                    DeleteKind::Category => {
                        self.refresh_categories();
                        self.refresh_transactions();
                    }
                }
                self.refresh_sync();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn delete_modal(&mut self, ctx: &egui::Context) {
        let Some(noun) = self
            .pending_delete
            .as_ref()
            .map(|pending| pending.kind.noun())
        else {
            return;
        };
        let mut confirm = false;
        let mut cancel = ctx.input(|input| input.key_pressed(egui::Key::Escape));
        egui::Window::new("Confirm delete")
            .collapsible(false)
            .resizable(false)
            .anchor(egui::Align2::CENTER_CENTER, egui::vec2(0.0, 0.0))
            .show(ctx, |ui| {
                ui.label(format!("Delete this {noun}? This cannot be undone."));
                ui.add_space(8.0);
                ui.horizontal(|ui| {
                    if ui.button("Cancel").clicked() {
                        cancel = true;
                    }
                    if ui
                        .add(egui::Button::new("Delete").fill(Color32::from_rgb(229, 57, 53)))
                        .clicked()
                    {
                        confirm = true;
                    }
                });
            });
        if confirm {
            self.confirm_pending_delete();
        } else if cancel {
            self.pending_delete = None;
        }
    }

    fn erase_modal(&mut self, ctx: &egui::Context) {
        if !self.pending_erase {
            return;
        }
        let mut confirm = false;
        let mut cancel = ctx.input(|input| input.key_pressed(egui::Key::Escape));
        egui::Window::new("Erase all data")
            .collapsible(false)
            .resizable(false)
            .show(ctx, |ui| {
                ui.label(
                    "This permanently deletes all local records, sync state, cached rates, \
                     relay overrides, and the signing key on this device.",
                );
                ui.label("This cannot be undone.");
                ui.add_space(6.0);
                ui.horizontal(|ui| {
                    if ui
                        .add(
                            egui::Button::new("Erase everything")
                                .fill(Color32::from_rgb(229, 57, 53)),
                        )
                        .clicked()
                    {
                        confirm = true;
                    }
                    if ui.button("Cancel").clicked() {
                        cancel = true;
                    }
                });
            });
        if confirm {
            self.pending_erase = false;
            self.perform_erase();
        } else if cancel {
            self.pending_erase = false;
        }
    }

    fn perform_erase(&mut self) {
        self.cancel_auto_sync();
        match self.core.erase_all_data(now_ms()) {
            Ok(()) => {
                self.ai_client.logout();
                self.ai_messages.clear();
                self.ai_history.clear();
                self.ai_balance = None;
                self.ai_connected = false;
                self.generated_nsec = None;
                self.generated_nsec_revealed = false;
                self.import_secret.clear();
                self.backup_text.clear();
                self.restore_text.clear();
                self.sync_report.clear();
                self.relay_statuses.clear();
                self.set_ok("All local data erased; guest mode restored");
                self.refresh_all();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn handle_shortcuts(&mut self, ctx: &egui::Context) {
        let mut next_tab: Option<Tab> = None;
        let mut refresh = false;
        ctx.input_mut(|input| {
            if !input.modifiers.command {
                return;
            }
            for (key, tab) in [
                (egui::Key::Num1, Tab::Dashboard),
                (egui::Key::Num2, Tab::Transactions),
                (egui::Key::Num3, Tab::Journal),
                (egui::Key::Num4, Tab::Budgets),
                (egui::Key::Num5, Tab::Recurring),
                (egui::Key::Num6, Tab::Assistant),
                (egui::Key::Num7, Tab::Settings),
            ] {
                if input.consume_key(egui::Modifiers::COMMAND, key) {
                    next_tab = Some(tab);
                }
            }
            if input.consume_key(egui::Modifiers::COMMAND, egui::Key::R) {
                refresh = true;
            }
        });
        if let Some(tab) = next_tab {
            self.tab = tab;
            self.refresh_all();
        }
        if refresh {
            self.refresh_all();
            self.set_ok("Refreshed");
        }
    }

    fn status_bar(&mut self, ctx: &egui::Context) {
        egui::TopBottomPanel::bottom("pocketzap_status")
            .frame(
                egui::Frame::NONE
                    .fill(pz().surface)
                    .inner_margin(egui::Margin::symmetric(16, 7))
                    .stroke(egui::Stroke::new(1.0_f32, pz().border_soft)),
            )
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    if !self.error.is_empty() {
                        ui.colored_label(
                            pz().expense,
                            RichText::new(format!("Error · {}", self.error)).size(11.0),
                        );
                    } else {
                        ui.colored_label(pz().income, RichText::new(&self.status).size(11.0));
                    }
                    ui.separator();
                    if let Some(sync) = &self.sync {
                        ui.label(
                            RichText::new(format!(
                                "{} · pending {}",
                                if sync.online { "Online" } else { "Offline" },
                                sync.pending
                            ))
                            .size(10.5)
                            .color(pz().muted),
                        );
                    }
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(
                            RichText::new("Cmd/Ctrl+1-6 tabs · Cmd/Ctrl+R refresh")
                                .size(10.0)
                                .color(pz().muted),
                        );
                    });
                });
            });
    }

    fn info_str(&self, key: &str) -> String {
        self.account_info
            .as_ref()
            .and_then(|value| value.get(key))
            .and_then(|value| value.as_str())
            .unwrap_or("")
            .to_string()
    }

    fn info_bool(&self, key: &str) -> bool {
        self.account_info
            .as_ref()
            .and_then(|value| value.get(key))
            .and_then(|value| value.as_bool())
            .unwrap_or(false)
    }

    // -- Refresh -----------------------------------------------------------

    fn refresh_all(&mut self) {
        self.refresh_accounts();
        self.refresh_assets();
        self.refresh_categories();
        self.refresh_transactions();
        self.refresh_journal();
        self.refresh_budgets();
        self.refresh_recurring();
        self.refresh_dashboard();
        self.refresh_relays();
        self.refresh_rates();
        self.refresh_account_info();
        if let Ok(synced) = self.core.get_preferences() {
            if let Some(code) = synced.app_lang {
                let remote_lang = i18n::PzLang::from_key(&code);
                if remote_lang != self.appearance.lang {
                    self.appearance.lang = remote_lang;
                    self.appearance.save(self.appearance_path.as_deref());
                }
            }
        }
    }

    fn refresh_accounts(&mut self) {
        let result = self.core.list_accounts();
        if let Some(value) = self.capture(result) {
            self.accounts = value;
        }
    }

    fn refresh_assets(&mut self) {
        let result = self.core.list_assets();
        if let Some(value) = self.capture(result) {
            self.assets = value;
        }
    }

    fn refresh_categories(&mut self) {
        let result = self.core.list_categories();
        if let Some(value) = self.capture(result) {
            self.categories = value;
        }
    }

    fn refresh_transactions(&mut self) {
        let filter = TransactionFilter {
            tx_type: if self.tx_filter_type == "all" {
                None
            } else {
                Some(self.tx_filter_type.clone())
            },
            category: nonempty(&self.tx_filter_category),
            account_id: None,
            unit: None,
            search: None,
            start_date: None,
            end_date: None,
            limit: Some(500),
        };
        let result = self.core.filter_transactions(&filter);
        if let Some(value) = self.capture(result) {
            self.transactions = value;
        }
    }

    fn refresh_journal(&mut self) {
        let filter = JournalFilter {
            tag: nonempty(&self.journal_tag),
            search: nonempty(&self.journal_search),
            start_date: None,
            end_date: None,
            limit: Some(500),
        };
        let result = self.core.filter_journal(&filter);
        if let Some(value) = self.capture(result) {
            self.journal = value;
        }
        let tags = self.core.journal_tags();
        if let Some(value) = self.capture(tags) {
            self.journal_tags = value.into_iter().collect();
        }
    }

    fn refresh_budgets(&mut self) {
        let now = now_ms();
        let result = self.core.list_budgets();
        if let Some(value) = self.capture(result) {
            self.budgets = value;
        }
        let progress = self.core.all_budget_progress(now);
        if let Some(value) = self.capture(progress) {
            self.budget_progress = value;
        }
        let alerts = self.core.budget_alerts(now);
        if let Some(value) = self.capture(alerts) {
            self.budget_alerts = value;
        }
    }

    fn refresh_recurring(&mut self) {
        let now = now_ms();
        let result = self.core.list_recurring();
        if let Some(value) = self.capture(result) {
            self.recurring = value;
        }
        let upcoming = self.core.upcoming_recurring(30, now);
        if let Some(value) = self.capture(upcoming) {
            self.upcoming = value;
        }
        let stats = self.core.recurring_stats(now);
        if let Some(value) = self.capture(stats) {
            self.recurring_stats = Some(value);
        }
    }

    fn refresh_dashboard(&mut self) {
        let now = now_ms();
        let (start, end) = month_bounds(now);
        let snapshot = self.core.dashboard_snapshot(start, end);
        if let Some(value) = self.capture(snapshot) {
            self.dashboard = Some(value);
        }
        let stats = self.core.transaction_stats(now);
        if let Some(value) = self.capture(stats) {
            self.stats = Some(value);
        }
        let sync = self.core.sync_status();
        if let Some(value) = self.capture(sync) {
            self.sync = Some(value);
        }
        let alerts = self.core.budget_alerts(now);
        if let Some(value) = self.capture(alerts) {
            self.budget_alerts = value;
        }
        let spending = self.core.spending_by_category(30, now);
        if let Some(value) = self.capture(spending) {
            self.spending = value;
        }
        let trend = self.core.spending_trend(30, now);
        if let Some(value) = self.capture(trend) {
            self.spending_trend = Some(value);
        }
    }

    fn refresh_relays(&mut self) {
        let result = self.core.relays();
        if let Some(value) = self.capture(result) {
            self.relays = value;
        }
    }

    fn refresh_rates(&mut self) {
        let result = self.core.cached_rates();
        if let Some(value) = self.capture(result) {
            self.rates = value
                .into_iter()
                .map(|quote| RateRow {
                    currency: quote.currency,
                    btc_rate: quote.btc_rate,
                    btc_usd: quote.btc_usd,
                    updated_at_ms: quote.updated_at_ms,
                })
                .collect();
        }
    }

    fn refresh_sync(&mut self) {
        let result = self.core.sync_status();
        if let Some(value) = self.capture(result) {
            self.sync = Some(value);
        }
    }

    fn refresh_account_info(&mut self) {
        let result = self.core.account_info();
        if let Some(value) = self.capture(result) {
            self.account_info = Some(value);
        }
    }

    // -- Mutation actions --------------------------------------------------

    fn save_quick_account(&mut self) {
        let form = self.quick_account.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Account name is required".to_string();
            return;
        }
        let opening_balance = match form.opening_balance.trim() {
            "" => 0.0,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Opening balance must be a number".to_string();
                    return;
                }
            },
        };
        let id = self.next_id("acc");
        let account = LedgerAccount {
            id,
            owner: String::new(),
            name,
            currency: CurrencyCode::parse(&form.currency),
            opening_balance,
            is_default: false,
            created_at: 0,
            updated_at: 0,
        };
        let result = self.core.upsert_account(account, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Account {} created", saved.name));
                self.quick_account = QuickAccountForm {
                    currency: "SATS".to_string(),
                    ..QuickAccountForm::default()
                };
                self.refresh_accounts();
                self.refresh_dashboard();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_quick_asset(&mut self) {
        let form = self.quick_asset.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Asset name is required".to_string();
            return;
        }
        let id = self.next_id("ast");
        let asset = InvestmentAsset {
            id,
            owner: String::new(),
            name,
            subtype: form.subtype,
            symbol: form.symbol.trim().to_string(),
            created_at: 0,
            updated_at: 0,
        };
        let result = self.core.upsert_asset(asset, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Asset {} created", saved.name));
                self.quick_asset = QuickAssetForm::default();
                self.refresh_assets();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_account_form(&mut self) {
        let form = self.account_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Account name is required".to_string();
            return;
        }
        let opening_balance = match form.opening_balance.trim() {
            "" => 0.0,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Opening balance must be a number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("acc"));
        let account = LedgerAccount {
            id,
            owner: String::new(),
            name,
            currency: CurrencyCode::parse(&form.currency),
            opening_balance,
            is_default: form.is_default,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_account(account, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Account {} saved", saved.name));
                self.account_form = AccountForm::default();
                self.refresh_accounts();
                self.refresh_dashboard();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn save_asset_form(&mut self) {
        let form = self.asset_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Asset name is required".to_string();
            return;
        }
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("ast"));
        let asset = InvestmentAsset {
            id,
            owner: String::new(),
            name,
            subtype: form.subtype,
            symbol: form.symbol.trim().to_string(),
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_asset(asset, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Asset {} saved", saved.name));
                self.asset_form = AssetForm::default();
                self.refresh_assets();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_account(&mut self, account: &LedgerAccount) {
        self.account_form = AccountForm {
            editing_id: Some(account.id.clone()),
            name: account.name.clone(),
            currency: account.currency.code().to_string(),
            opening_balance: fmt_num(account.opening_balance),
            is_default: account.is_default,
            created_at: account.created_at,
        };
    }

    fn edit_asset(&mut self, asset: &InvestmentAsset) {
        self.asset_form = AssetForm {
            editing_id: Some(asset.id.clone()),
            name: asset.name.clone(),
            subtype: asset.subtype,
            symbol: asset.symbol.clone(),
            created_at: asset.created_at,
        };
    }

    fn edit_transaction(&mut self, tx: &Transaction) {
        self.tx_form = TxForm {
            editing_id: Some(tx.id.clone()),
            tx_type: tx.tx_type,
            amount: fmt_num(tx.amount),
            unit: tx.unit.code().to_string(),
            date: format_date(tx.created_at),
            description: tx.description.clone().unwrap_or_default(),
            category: tx.category.clone().unwrap_or_default(),
            account_id: tx.account_id.clone().unwrap_or_default(),
            from_account_id: tx.from_account_id.clone().unwrap_or_default(),
            to_account_id: tx.to_account_id.clone().unwrap_or_default(),
            asset_id: tx.asset_id.clone().unwrap_or_default(),
            asset_quantity: tx.asset_quantity.map(fmt_num).unwrap_or_default(),
            direction_in: tx.direction != Some(AdjustmentDirection::Out),
            created_at: tx.created_at,
        };
    }

    fn save_tx_form(&mut self) {
        let form = self.tx_form.clone();
        let amount = match form.amount.replace(',', "").trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Amount must be a positive number".to_string();
                return;
            }
        };
        let created_at = if form.date.trim().is_empty() {
            if form.created_at > 0 {
                form.created_at
            } else {
                now_ms()
            }
        } else {
            match parse_date_ms(&form.date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let asset_quantity = match form.asset_quantity.trim() {
            "" => None,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => Some(value),
                _ => {
                    self.error = "Asset quantity must be a number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("tx"));
        let unit_code = form.unit.trim().to_uppercase();
        let is_sats_unit = unit_code.is_empty() || unit_code == "SATS";
        let price_code = self.price_currency.trim().to_uppercase();
        let fiat_code = if is_sats_unit || unit_code == "BTC" {
            price_code
        } else {
            unit_code.clone()
        };
        let rate = self.rate_for(&fiat_code);
        let fiat_currency_code = CurrencyCode::parse(&fiat_code);
        let (sats_amount, fiat_amount, fiat_currency) = if is_sats_unit {
            let sats = Some(amount.round() as i64);
            let fiat = if rate > 0.0 {
                Some((amount / 100_000_000.0) * rate)
            } else {
                None
            };
            (sats, fiat, fiat.map(|_| fiat_currency_code.clone()))
        } else if unit_code == "BTC" {
            let sats = Some((amount * 100_000_000.0).round() as i64);
            let fiat = if rate > 0.0 { Some(amount * rate) } else { None };
            (sats, fiat, fiat.map(|_| fiat_currency_code.clone()))
        } else if rate > 0.0 {
            let sats = Some(((amount / rate) * 100_000_000.0).round() as i64);
            (sats, Some(amount), Some(fiat_currency_code))
        } else {
            (None, Some(amount), Some(fiat_currency_code))
        };
        let mut tx = Transaction {
            id,
            owner: String::new(),
            tx_type: form.tx_type,
            amount,
            unit: CurrencyCode::parse(&form.unit),
            fiat_amount,
            fiat_currency,
            sats_amount,
            description: nonempty(&form.description),
            category: nonempty(&form.category),
            direction: None,
            account_id: None,
            from_account_id: None,
            to_account_id: None,
            target_amount: None,
            asset_id: None,
            asset_quantity: None,
            tags: Vec::new(),
            attachment_url: None,
            sender: None,
            sender_pubkey: None,
            recipient: None,
            bolt11: None,
            preimage: None,
            event_id: None,
            relay: None,
            is_manual: true,
            created_at,
            updated_at: 0,
        };
        match form.tx_type {
            TxType::Income | TxType::Expense | TxType::Adjustment => {
                tx.account_id = nonempty(&form.account_id);
                if form.tx_type == TxType::Adjustment {
                    tx.direction = Some(if form.direction_in {
                        AdjustmentDirection::In
                    } else {
                        AdjustmentDirection::Out
                    });
                }
            }
            TxType::Transfer => {
                tx.from_account_id = nonempty(&form.from_account_id);
                tx.to_account_id = nonempty(&form.to_account_id);
            }
            TxType::Investment => {
                tx.from_account_id = nonempty(&form.from_account_id);
                tx.asset_id = nonempty(&form.asset_id);
                tx.asset_quantity = asset_quantity;
            }
            TxType::InvestmentReturn => {
                tx.to_account_id = nonempty(&form.to_account_id);
                tx.asset_id = nonempty(&form.asset_id);
                tx.asset_quantity = asset_quantity;
            }
        }
        let result = self.core.upsert_transaction(tx, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!(
                    "{} transaction saved",
                    tx_type_label(saved.tx_type)
                ));
                self.tx_form = TxForm::default();
                self.refresh_transactions();
                self.refresh_dashboard();
                self.refresh_sync();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_journal(&mut self, entry: &JournalEntry) {
        self.journal_form = JournalForm {
            editing_id: Some(entry.id.clone()),
            title: entry.title.clone(),
            text: entry.text.clone(),
            tags: entry.tags.join(", "),
            mood: entry
                .mood
                .as_ref()
                .map(|mood| match mood {
                    JournalMood::Great => "great".to_string(),
                    JournalMood::Good => "good".to_string(),
                    JournalMood::Neutral => "neutral".to_string(),
                    JournalMood::Stressed => "stressed".to_string(),
                    JournalMood::Reflective => "reflective".to_string(),
                    JournalMood::Custom(value) => value.clone(),
                })
                .unwrap_or_else(|| "none".to_string()),
            created_at: entry.created_at,
        };
    }

    fn save_journal_form(&mut self) {
        let form = self.journal_form.clone();
        let text = form.text.trim().to_string();
        if text.is_empty() && form.title.trim().is_empty() {
            self.error = "Journal needs some text".to_string();
            return;
        }
        let title = journal_title_from_text(&text);
        let title = if title.is_empty() {
            form.title.trim().to_string()
        } else {
            title
        };
        let tags: Vec<String> = form
            .tags
            .split(',')
            .map(str::trim)
            .filter(|tag| !tag.is_empty())
            .map(str::to_string)
            .collect();
        let tag = tags
            .first()
            .cloned()
            .unwrap_or_else(|| "personal".to_string());
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("journal"));
        let entry = JournalEntry {
            id,
            owner: String::new(),
            title,
            text,
            tag,
            tags,
            mood: parse_mood(&form.mood),
            linked_transaction: None,
            event_id: None,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_journal(entry, now_ms());
        match result {
            Ok(_) => {
                self.set_ok("Journal entry saved");
                self.journal_form = JournalForm::default();
                self.refresh_journal();
                self.refresh_sync();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_budget(&mut self, budget: &Budget) {
        self.budget_form = BudgetForm {
            editing_id: Some(budget.id.clone()),
            name: budget.name.clone(),
            category_id: budget.category_id.clone(),
            amount: fmt_num(budget.amount),
            period: budget.period,
            alert_threshold: fmt_num(budget.alert_threshold),
            rollover: budget.rollover,
            is_active: budget.is_active,
            start_date: format_date(budget.start_date),
            end_date: budget.end_date.map(format_date).unwrap_or_default(),
            created_at: budget.created_at,
        };
    }

    fn save_budget_form(&mut self) {
        let form = self.budget_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Budget name is required".to_string();
            return;
        }
        let amount = match form.amount.trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Budget amount must be positive".to_string();
                return;
            }
        };
        let alert_threshold = match form.alert_threshold.trim() {
            "" => 0.7,
            raw => match raw.parse::<f64>() {
                Ok(value) if value.is_finite() => value,
                _ => {
                    self.error = "Alert threshold must be a number".to_string();
                    return;
                }
            },
        };
        let start_date = if form.start_date.trim().is_empty() {
            now_ms()
        } else {
            match parse_date_ms(&form.start_date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid start date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let end_date = if form.end_date.trim().is_empty() {
            None
        } else {
            match parse_date_ms(&form.end_date) {
                Some(value) => Some(value),
                None => {
                    self.error = "Invalid end date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("budget"));
        let budget = Budget {
            id,
            owner: String::new(),
            name,
            category_id: form.category_id.clone(),
            amount,
            currency: None,
            period: form.period,
            start_date,
            end_date,
            alert_threshold,
            rollover: form.rollover,
            is_active: form.is_active,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_budget(budget, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Budget {} saved", saved.name));
                self.budget_form = BudgetForm::default();
                self.refresh_budgets();
                self.refresh_dashboard();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn edit_recurring(&mut self, rule: &RecurringRule) {
        self.recurring_form = RecurringForm {
            editing_id: Some(rule.id.clone()),
            name: rule.name.clone(),
            description: rule.description.clone(),
            amount: fmt_num(rule.amount),
            tx_type: rule.tx_type,
            category_id: rule.category_id.clone().unwrap_or_default(),
            frequency: rule.frequency,
            interval: rule.interval.to_string(),
            start_date: format_date(rule.start_date),
            end_date: rule.end_date.map(format_date).unwrap_or_default(),
            count: rule.count.map(|c| c.to_string()).unwrap_or_default(),
            is_active: rule.is_active,
            generated_count: rule.generated_count,
            last_generated: rule.last_generated,
            next_due: rule.next_due,
            created_at: rule.created_at,
        };
    }

    fn save_recurring_form(&mut self) {
        let form = self.recurring_form.clone();
        let name = form.name.trim().to_string();
        if name.is_empty() {
            self.error = "Recurring rule name is required".to_string();
            return;
        }
        let amount = match form.amount.trim().parse::<f64>() {
            Ok(value) if value.is_finite() && value > 0.0 => value,
            _ => {
                self.error = "Recurring amount must be positive".to_string();
                return;
            }
        };
        let interval = match form.interval.trim() {
            "" => 1,
            raw => match raw.parse::<u32>() {
                Ok(value) if value >= 1 => value,
                _ => {
                    self.error = "Interval must be a whole number >= 1".to_string();
                    return;
                }
            },
        };
        let start_date = if form.start_date.trim().is_empty() {
            now_ms()
        } else {
            match parse_date_ms(&form.start_date) {
                Some(value) => value,
                None => {
                    self.error = "Invalid start date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let end_date = if form.end_date.trim().is_empty() {
            None
        } else {
            match parse_date_ms(&form.end_date) {
                Some(value) => Some(value),
                None => {
                    self.error = "Invalid end date (use YYYY-MM-DD)".to_string();
                    return;
                }
            }
        };
        let count = match form.count.trim() {
            "" => None,
            raw => match raw.parse::<u32>() {
                Ok(value) => Some(value),
                Err(_) => {
                    self.error = "Count must be a whole number".to_string();
                    return;
                }
            },
        };
        let id = form
            .editing_id
            .clone()
            .unwrap_or_else(|| self.next_id("recurring"));
        let rule = RecurringRule {
            id,
            owner: String::new(),
            name,
            description: form.description.trim().to_string(),
            amount,
            unit: CurrencyCode::Sats,
            account_id: None,
            tx_type: form.tx_type,
            category_id: nonempty(&form.category_id),
            frequency: form.frequency,
            interval,
            start_date,
            end_date,
            count,
            day_of_week: None,
            day_of_month: None,
            month_of_year: None,
            is_active: form.is_active,
            last_generated: form.last_generated,
            next_due: form.next_due,
            generated_count: form.generated_count,
            created_at: form.created_at,
            updated_at: 0,
        };
        let result = self.core.upsert_recurring(rule, now_ms());
        match result {
            Ok(saved) => {
                self.set_ok(format!("Recurring rule {} saved", saved.name));
                self.recurring_form = RecurringForm::default();
                self.refresh_recurring();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    // -- UI: shell ---------------------------------------------------------

    fn ensure_brand_textures(&mut self, ctx: &egui::Context) -> (egui::TextureId, egui::TextureId) {
        let body_id = self
            .splash_body_texture
            .get_or_insert_with(|| {
                let image = egui::ColorImage::from_rgba_unmultiplied(
                    [BRAND_ICON_SIZE, BRAND_ICON_SIZE],
                    SPLASH_BODY_RGBA,
                );
                ctx.load_texture("pocketzap-splash-body", image, egui::TextureOptions::LINEAR)
            })
            .id();
        let frame_id = self
            .splash_frame_texture
            .get_or_insert_with(|| {
                let image = egui::ColorImage::from_rgba_unmultiplied(
                    [BRAND_ICON_SIZE, BRAND_ICON_SIZE],
                    SPLASH_FRAME_RGBA,
                );
                ctx.load_texture("pocketzap-splash-frame", image, egui::TextureOptions::LINEAR)
            })
            .id();
        (body_id, frame_id)
    }

    fn top_bar(&mut self, ctx: &egui::Context) {
        let (body_id, frame_id) = self.ensure_brand_textures(ctx);
        egui::TopBottomPanel::top("pocketzap_top")
            .frame(
                egui::Frame::NONE
                    .fill(pz().surface)
                    .inner_margin(egui::Margin::symmetric(16, 9))
                    .stroke(egui::Stroke::new(1.0_f32, pz().border_soft)),
            )
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    let (rect, _) =
                        ui.allocate_exact_size(egui::vec2(32.0, 32.0), egui::Sense::hover());
                    ui.put(
                        rect,
                        egui::Image::new((body_id, egui::vec2(32.0, 32.0))).tint(pz().accent),
                    );
                    ui.put(
                        rect,
                        egui::Image::new((frame_id, egui::vec2(32.0, 32.0))).tint(pz().text),
                    );
                    ui.add_space(4.0);
                    ui.label(
                        RichText::new("PocketZap")
                            .size(17.0)
                            .strong()
                            .color(pz().text),
                    );
                    ui.label(RichText::new("Sovereign ledger").size(11.0).color(pz().muted));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        pz_chip(ui, "SQLite", pz().text2, pz().surface2);
                        if let Some(sync) = &self.sync {
                            let (text, color) = if sync.online {
                                ("Synced", pz().income)
                            } else {
                                ("Offline", pz().muted)
                            };
                            pz_chip(ui, text, color, pz().surface2);
                        }
                        let owner = self
                            .account_info
                            .as_ref()
                            .and_then(|info| info.get("owner"))
                            .and_then(|owner| owner.as_str())
                            .unwrap_or("");
                        if !owner.is_empty() {
                            let short: String = owner.chars().take(16).collect();
                            pz_chip(ui, &format!("@{short}"), pz().text2, pz().surface2);
                        }
                    });
                });
            });
    }

    fn side_bar(&mut self, ctx: &egui::Context) {
        egui::SidePanel::left("pocketzap_nav")
            .resizable(false)
            .default_width(if pz().compact { 184.0 } else { 208.0 })
            .frame(
                egui::Frame::NONE
                    .fill(pz().bg)
                    .inner_margin(egui::Margin::symmetric(12, 14)),
            )
            .show(ctx, |ui| {
                ui.label(
                    RichText::new("WORKSPACE")
                        .size(9.5)
                        .strong()
                        .color(pz().muted),
                );
                ui.add_space(4.0);
                for (index, tab) in Tab::ALL.iter().copied().enumerate() {
                    let selected = self.tab == tab;
                    let label = tab.label(self.appearance.lang);
                    let response = pz_nav_item(ui, &label, selected, index + 1);
                    if response.clicked() && !selected {
                        self.tab = tab;
                        self.refresh_all();
                    }
                }
                ui.add_space(10.0);
                ui.separator();
                let refresh = ui.add(
                    egui::Button::new(RichText::new("Refresh all").size(12.0))
                        .fill(pz().surface2)
                        .corner_radius(egui::CornerRadius::same(9))
                        .min_size(egui::vec2(ui.available_width(), 32.0)),
                );
                if refresh.clicked() {
                    self.refresh_all();
                    self.set_ok("Refreshed");
                }
                ui.with_layout(egui::Layout::bottom_up(egui::Align::LEFT), |ui| {
                    ui.label(
                        RichText::new("Cmd/Ctrl+1-7 · Cmd/Ctrl+R")
                            .size(9.5)
                            .color(pz().muted),
                    );
                    ui.add_space(6.0);
                    if let Some(sync) = &self.sync {
                        ui.label(
                            RichText::new(format!("Pending {}", sync.pending))
                                .size(10.5)
                                .color(pz().text2),
                        );
                        ui.label(
                            RichText::new(if sync.authenticated {
                                "Signed in"
                            } else {
                                "Guest mode"
                            })
                            .size(10.5)
                            .color(if sync.authenticated {
                                pz().income
                            } else {
                                pz().muted
                            }),
                        );
                    }
                    ui.label(RichText::new(&self.db_label).size(9.5).color(pz().muted));
                    ui.add_space(8.0);
                });
            });
    }

    fn central(&mut self, ctx: &egui::Context) {
        egui::CentralPanel::default().show(ctx, |ui| {
            egui::ScrollArea::vertical()
                .auto_shrink([false, false])
                .show(ui, |ui| match self.tab {
                    Tab::Dashboard => self.tab_dashboard(ui),
                    Tab::Transactions => self.tab_transactions(ui),
                    Tab::Journal => self.tab_journal(ui),
                    Tab::Budgets => self.tab_budgets(ui),
                    Tab::Recurring => self.tab_recurring(ui),
                    Tab::Assistant => self.tab_assistant(ui),
                    Tab::Settings => self.tab_settings(ui),
                });
        });
    }

    // -- UI: Dashboard -----------------------------------------------------

    fn tab_dashboard(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.vertical(|ui| {
                ui.label(
                    RichText::new("OVERVIEW")
                        .size(10.0)
                        .strong()
                        .color(pz().accent),
                );
                ui.label(
                    RichText::new("Dashboard")
                        .size(26.0)
                        .strong()
                        .color(pz().text),
                );
            });
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if ui
                    .add(
                        egui::Button::new(RichText::new("Refresh").size(12.0))
                            .fill(pz().surface2)
                            .corner_radius(egui::CornerRadius::same(9)),
                    )
                    .clicked()
                {
                    self.refresh_dashboard();
                    self.refresh_transactions();
                }
            });
        });
        ui.add_space(pz_gap());

        let has_account = !self.accounts.is_empty();
        let has_entry = !self.transactions.is_empty();
        let has_sync = self.sync.as_ref().is_some_and(|sync| sync.authenticated);
        let required_done = (has_account as usize) + (has_entry as usize);
        if !has_account || !has_entry {
            let title = match required_done {
                0 => "Get started",
                1 => "One step left",
                _ => "Finish setup",
            };
            let progress = format!("{required_done} of 2 required steps complete");
            pz_card_frame().show(ui, |ui| {
                pz_section(ui, "Welcome", title, Some(&progress));
                ui.add_space(6.0);
                ui.horizontal_wrapped(|ui| {
                    let account_label = if has_account {
                        "✓ Add a cash account"
                    } else {
                        "1. Add a cash account"
                    };
                    if ui.button(account_label).clicked() {
                        self.tab = Tab::Settings;
                        self.refresh_all();
                    }
                    let entry_label = if has_entry {
                        "✓ Record an entry"
                    } else {
                        "2. Record an entry"
                    };
                    if ui.button(entry_label).clicked() {
                        self.tab = Tab::Transactions;
                        self.refresh_all();
                    }
                    let sync_label = if has_sync {
                        "✓ Connect Nostr (optional)"
                    } else {
                        "3. Connect Nostr (optional)"
                    };
                    if ui.button(sync_label).clicked() {
                        self.tab = Tab::Settings;
                        self.refresh_all();
                    }
                });
            });
            ui.add_space(pz_gap());
        }

        let Some(snapshot) = self.dashboard.clone() else {
            ui.colored_label(pz().expense, "Dashboard unavailable");
            return;
        };

        let primary_unit = snapshot.balances_by_currency.keys().next().cloned();

        egui::Frame::NONE
            .fill(pz().accent_deep)
            .stroke(egui::Stroke::new(1.0_f32, pz().accent.gamma_multiply(0.65)))
            .corner_radius(egui::CornerRadius::same(20))
            .inner_margin(egui::Margin::same(20))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new("Cash balance")
                            .size(12.0)
                            .strong()
                            .color(Color32::from_white_alpha(210)),
                    );
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        pz_chip(
                            ui,
                            "Private",
                            Color32::from_white_alpha(180),
                            Color32::from_white_alpha(28),
                        );
                    });
                });
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(fmt_num(snapshot.primary_cash_balance))
                            .size(38.0)
                            .strong()
                            .color(Color32::WHITE),
                    );
                    if let Some(unit) = &primary_unit {
                        ui.label(
                            RichText::new(unit)
                                .size(15.0)
                                .color(Color32::from_white_alpha(190)),
                        );
                    }
                });
                let net = snapshot.period_totals.net_cash_flow;
                ui.label(
                    RichText::new(format!(
                        "{} {} this month",
                        if net >= 0.0 { "+" } else { "-" },
                        fmt_num(net.abs())
                    ))
                    .size(11.0)
                    .color(Color32::from_white_alpha(200)),
                );
                let others: Vec<(&String, &f64)> = snapshot
                    .balances_by_currency
                    .iter()
                    .filter(|(unit, amount)| {
                        primary_unit.as_deref() != Some(unit.as_str()) && amount.abs() > 0.0000001
                    })
                    .collect();
                if !others.is_empty() {
                    ui.add_space(4.0);
                    ui.horizontal_wrapped(|ui| {
                        for (unit, amount) in others {
                            pz_chip(
                                ui,
                                &format!("{unit} {}", fmt_num(*amount)),
                                Color32::WHITE,
                                Color32::from_white_alpha(30),
                            );
                        }
                    });
                }
            });

        ui.add_space(pz_gap());
        let mut go_ledger = false;
        let mut go_journal = false;
        ui.horizontal(|ui| {
            if pz_quick_action(ui, "Expense", pz().expense) {
                go_ledger = true;
            }
            if pz_quick_action(ui, "Income", pz().income) {
                go_ledger = true;
            }
            if pz_quick_action(ui, "Journal", pz().zap) {
                go_journal = true;
            }
        });
        if go_ledger {
            self.tab = Tab::Transactions;
            self.refresh_all();
        }
        if go_journal {
            self.tab = Tab::Journal;
            self.refresh_all();
        }

        if let Some(trend) = self.spending_trend.clone() {
            ui.add_space(pz_gap());
            pz_card_frame().show(ui, |ui| {
                ui.horizontal(|ui| {
                    ui.vertical(|ui| {
                        pz_section(ui, "Analytics", "Spending this month", Some("Last 4 weeks"));
                    });
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        let (label, color) = match trend.trend.as_str() {
                            "increasing" => ("Rising", pz().expense),
                            "decreasing" => ("Falling", pz().income),
                            _ => ("Stable", pz().muted),
                        };
                        pz_chip(ui, label, color, pz().surface2);
                    });
                });
                ui.add_space(6.0);
                let today = now_ms() / MS_PER_DAY;
                let bars: Vec<(String, f64)> = (0..4)
                    .map(|week| {
                        let start = today - 27 + week * 7;
                        let value = (start..start + 7)
                            .map(|day| {
                                trend
                                    .daily_spending
                                    .get(&day.to_string())
                                    .copied()
                                    .unwrap_or(0.0)
                            })
                            .sum();
                        (format!("W{}", week + 1), value)
                    })
                    .collect();
                let max_value = bars
                    .iter()
                    .map(|(_, value)| *value)
                    .fold(0.0_f64, f64::max)
                    .max(1.0);
                let chart_height = 94.0_f64;
                ui.horizontal(|ui| {
                    for (label, value) in &bars {
                        let (rect, _) = ui.allocate_exact_size(
                            egui::vec2(30.0, chart_height as f32),
                            egui::Sense::hover(),
                        );
                        let bar_height =
                            (value / max_value * (chart_height - 18.0)).max(3.0) as f32;
                        let bar_rect = egui::Rect::from_min_max(
                            egui::pos2(rect.left() + 6.0, rect.bottom() - 18.0 - bar_height),
                            egui::pos2(rect.right() - 6.0, rect.bottom() - 18.0),
                        );
                        let color = if *value >= max_value {
                            pz().accent
                        } else {
                            pz().accent.gamma_multiply(0.55)
                        };
                        ui.painter()
                            .rect_filled(bar_rect, egui::CornerRadius::same(5), color);
                        ui.painter().text(
                            egui::pos2(rect.center().x, rect.bottom() - 8.0),
                            egui::Align2::CENTER_CENTER,
                            label,
                            egui::FontId::proportional(9.0),
                            pz().muted,
                        );
                    }
                });
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(format!("Daily avg {}", fmt_num(trend.daily_average)))
                            .size(10.5)
                            .color(pz().muted),
                    );
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(
                            RichText::new(format!("{} expenses", trend.transaction_count))
                                .size(10.5)
                                .color(pz().muted),
                        );
                    });
                });
            });
        }

        let mut go_budgets = false;
        if let Some(progress) = self.budget_progress.first().cloned() {
            let name = self
                .budgets
                .iter()
                .find(|budget| budget.id == progress.budget_id)
                .map(|budget| budget.name.clone())
                .unwrap_or_else(|| "Budget goal".to_string());
            let color = health_color(progress.health);
            ui.add_space(pz_gap());
            pz_card_frame().show(ui, |ui| {
                pz_section(ui, "Goal", "Budget focus", Some("Stay on track this period"));
                ui.add_space(4.0);
                ui.label(RichText::new(name).size(14.0).strong().color(pz().text));
                ui.add(
                    egui::ProgressBar::new((progress.percentage / 100.0).clamp(0.0, 1.0) as f32)
                        .desired_height(8.0)
                        .fill(color),
                );
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(format!(
                            "{} of {}",
                            fmt_num(progress.spent),
                            fmt_num(progress.limit)
                        ))
                        .size(10.5)
                        .color(pz().muted),
                    );
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui
                            .button(RichText::new("View goal").size(11.0).color(pz().accent))
                            .clicked()
                        {
                            go_budgets = true;
                        }
                    });
                });
            });
        }
        if go_budgets {
            self.tab = Tab::Budgets;
            self.refresh_all();
        }

        ui.add_space(pz_gap());
        pz_card_frame().show(ui, |ui| {
            pz_section(
                ui,
                "This month",
                "Cash flow",
                Some("Operating totals from the Rust ledger"),
            );
            ui.add_space(6.0);
            let totals = &snapshot.period_totals;
            ui.columns(2, |cols| {
                pz_stat(&mut cols[0], "Income", totals.income, pz().income);
                pz_stat(&mut cols[1], "Expenses", totals.expenses, pz().expense);
            });
            ui.add_space(6.0);
            ui.columns(2, |cols| {
                pz_stat(&mut cols[0], "Invested", totals.invested, pz().zap);
                let net_color = if totals.net_cash_flow >= 0.0 {
                    pz().income
                } else {
                    pz().expense
                };
                pz_stat(&mut cols[1], "Net flow", totals.net_cash_flow, net_color);
            });
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("Returned").size(11.0).color(pz().muted));
                ui.label(
                    RichText::new(fmt_num(totals.returned))
                        .size(12.0)
                        .strong()
                        .color(pz().income),
                );
                if totals.adjustments != 0.0 {
                    ui.label(
                        RichText::new(format!("Adjustments {}", fmt_num(totals.adjustments)))
                            .size(11.0)
                            .color(pz().muted),
                    );
                }
            });
        });

        if !self.budget_alerts.is_empty() {
            ui.add_space(pz_gap());
            pz_card_frame().show(ui, |ui| {
                pz_section(
                    ui,
                    "Guardrails",
                    "Budget alerts",
                    Some("Approaching or over limit"),
                );
                ui.add_space(6.0);
                for alert in self.budget_alerts.clone() {
                    let name = self
                        .budgets
                        .iter()
                        .find(|budget| budget.id == alert.budget_id)
                        .map(|budget| budget.name.clone())
                        .unwrap_or_else(|| alert.budget_id.clone());
                    let color = health_color(alert.health);
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(name).size(13.0).strong().color(pz().text));
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            ui.label(
                                RichText::new(format!(
                                    "{:.0}% · {}",
                                    alert.percentage,
                                    health_label(alert.health)
                                ))
                                .size(11.0)
                                .color(color),
                            );
                        });
                    });
                    ui.add(
                        egui::ProgressBar::new((alert.percentage / 100.0).clamp(0.0, 1.0) as f32)
                            .desired_height(6.0)
                            .fill(color),
                    );
                    ui.label(
                        RichText::new(format!(
                            "{} of {}",
                            fmt_num(alert.spent),
                            fmt_num(alert.limit)
                        ))
                        .size(10.5)
                        .color(pz().muted),
                    );
                }
            });
        }

        if !self.spending.is_empty() {
            ui.add_space(pz_gap());
            pz_card_frame().show(ui, |ui| {
                pz_section(ui, "Insights", "Spending by category", Some("Last 30 days"));
                ui.add_space(6.0);
                for item in self.spending.iter().take(6) {
                    let color = parse_hex_color(&item.color);
                    ui.horizontal(|ui| {
                        ui.label(
                            RichText::new(format!("{} {}", item.icon, item.name))
                                .size(13.0)
                                .color(pz().text),
                        );
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            ui.label(
                                RichText::new(format!("{:.0}%", item.percentage))
                                    .size(10.5)
                                    .color(pz().muted),
                            );
                            ui.label(
                                RichText::new(fmt_num(item.amount))
                                    .size(12.0)
                                    .strong()
                                    .color(pz().text2),
                            );
                        });
                    });
                    ui.add(
                        egui::ProgressBar::new((item.percentage / 100.0).clamp(0.0, 1.0) as f32)
                            .desired_height(6.0)
                            .fill(color),
                    );
                }
            });
        }

        ui.add_space(pz_gap());
        pz_card_frame().show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.vertical(|ui| {
                    pz_section(ui, "Ledger", "Recent activity", Some("Newest first"));
                });
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui
                        .button(RichText::new("View all").size(11.0).color(pz().accent))
                        .clicked()
                    {
                        self.tab = Tab::Transactions;
                        self.refresh_all();
                    }
                });
            });
            ui.add_space(6.0);
            if self.transactions.is_empty() {
                ui.label(
                    RichText::new("No transactions yet. Add your first entry from the Ledger.")
                        .size(11.5)
                        .color(pz().muted),
                );
            } else {
                for tx in self.transactions.iter().take(5) {
                    let color = tx_type_color(tx.tx_type);
                    ui.horizontal(|ui| {
                        let (bar, _) =
                            ui.allocate_exact_size(egui::vec2(3.0, 30.0), egui::Sense::hover());
                        ui.painter()
                            .rect_filled(bar, egui::CornerRadius::same(2), color);
                        ui.add_space(4.0);
                        ui.vertical(|ui| {
                            let title = tx
                                .description
                                .clone()
                                .filter(|title| !title.is_empty())
                                .unwrap_or_else(|| tx_type_label(tx.tx_type).to_string());
                            ui.label(RichText::new(title).size(13.0).color(pz().text));
                            ui.label(
                                RichText::new(format!(
                                    "{} · {}",
                                    tx_type_label(tx.tx_type),
                                    format_date(tx.created_at)
                                ))
                                .size(10.0)
                                .color(pz().muted),
                            );
                        });
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            ui.label(
                                RichText::new(fmt_signed_amount(tx))
                                    .size(12.5)
                                    .strong()
                                    .color(color),
                            );
                        });
                    });
                }
            }
        });

        ui.add_space(pz_gap());
        pz_card_frame().show(ui, |ui| {
            pz_section(
                ui,
                "Portfolio",
                "Asset positions",
                Some("Quantity and cost basis"),
            );
            ui.add_space(6.0);
            if snapshot.asset_positions.is_empty() {
                ui.label(
                    RichText::new("No investment positions yet.")
                        .size(11.5)
                        .color(pz().muted),
                );
            } else {
                for (asset_id, position) in &snapshot.asset_positions {
                    ui.horizontal(|ui| {
                        ui.label(
                            RichText::new(asset_label(&self.assets, asset_id))
                                .size(13.0)
                                .color(pz().text),
                        );
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            ui.label(
                                RichText::new(format!("{} units", fmt_num(position.quantity)))
                                    .size(12.0)
                                    .color(pz().text),
                            );
                            ui.label(
                                RichText::new(format!("cost {}", fmt_num(position.cost_basis)))
                                    .size(10.0)
                                    .color(pz().muted),
                            );
                        });
                    });
                }
            }
        });
    }

    // -- UI: Transactions --------------------------------------------------

    /// Effective BTC rate for a currency from the cached rate table.
    fn rate_for(&self, currency: &str) -> f64 {
        let code = currency.trim().to_uppercase();
        if code.is_empty() || code == "SATS" || code == "BTC" {
            return 0.0;
        }
        self.rates
            .iter()
            .find(|row| row.currency.eq_ignore_ascii_case(&code))
            .map(|row| row.btc_rate)
            .filter(|rate| *rate > 0.0)
            .unwrap_or(0.0)
    }

    fn fiat_rate(&self) -> f64 {
        self.rate_for(&self.price_currency)
    }

    /// Fiat value for a sats amount in the configured display currency.
    fn fiat_text(&self, sats: f64) -> Option<String> {
        let rate = self.fiat_rate();
        if rate <= 0.0 || !sats.is_finite() || sats <= 0.0 {
            return None;
        }
        let value = (sats / 100_000_000.0) * rate;
        if !value.is_finite() || value <= 0.0 {
            return None;
        }
        let code = self.price_currency.trim().to_uppercase();
        Some(format!("{} {}", fmt_fiat(value, &code), code))
    }

    /// Primary and secondary amount strings for the selected ledger unit.
    fn tx_amount_display(&self, tx: &Transaction) -> (String, Option<String>) {
        let sign = match tx.tx_type {
            TxType::Income | TxType::InvestmentReturn => "+",
            TxType::Expense | TxType::Investment => "-",
            TxType::Adjustment => {
                if matches!(tx.direction, Some(AdjustmentDirection::Out)) {
                    "-"
                } else {
                    "+"
                }
            }
            TxType::Transfer => "",
        };
        let unit = tx.unit.code().to_uppercase();
        let amount = tx.amount.abs();
        let is_sats_unit = unit.is_empty() || unit == "SATS";

        let sats = if is_sats_unit {
            Some(amount)
        } else if let Some(sats) = tx.sats_amount.filter(|sats| *sats > 0) {
            Some(sats as f64)
        } else if unit == "BTC" {
            Some(amount * 100_000_000.0)
        } else {
            let rate = self.rate_for(&unit);
            if rate > 0.0 {
                Some((amount / rate) * 100_000_000.0)
            } else {
                None
            }
        };

        let sats_secondary = sats.map(|sats| format!("⚡ {} sats", fmt_num(sats)));
        let sats_primary = sats.map(|sats| format!("{} sats", fmt_num(sats)));
        let own_text = if is_sats_unit {
            sats_primary.clone()
        } else {
            Some(format!("{} {}", fmt_num(amount), unit))
        };
        let fiat = sats.and_then(|sats| self.fiat_text(sats));

        if self.tx_display_unit == "fiat" {
            if is_sats_unit {
                if let Some(fiat) = fiat.clone() {
                    return (format!("{sign}{fiat}"), sats_secondary);
                }
                return (
                    format!("{sign}{}", sats_primary.or(own_text).unwrap_or_default()),
                    None,
                );
            }
            if let Some(own) = own_text.clone() {
                return (format!("{sign}{own}"), sats_secondary);
            }
            if let Some(fiat) = fiat {
                return (format!("{sign}{fiat}"), sats_secondary);
            }
            return (format!("{sign}{}", own_text.unwrap_or_default()), None);
        }

        if let Some(sats_primary) = sats_primary {
            let secondary = if is_sats_unit {
                fiat.map(|f| format!("≈ {f}"))
            } else {
                own_text
            };
            return (format!("{sign}{sats_primary}"), secondary);
        }
        (format!("{sign}{}", own_text.unwrap_or_default()), None)
    }

    fn unit_toggle_ui(&mut self, ui: &mut egui::Ui) {
        let fiat_available = self.fiat_rate() > 0.0;
        let fiat_label = self.price_currency.trim().to_uppercase();
        ui.horizontal(|ui| {
            if pz_unit_button(ui, "Sats", self.tx_display_unit != "fiat").clicked() {
                self.tx_display_unit = "sats".to_string();
            }
            if fiat_available
                && pz_unit_button(ui, &fiat_label, self.tx_display_unit == "fiat").clicked()
            {
                self.tx_display_unit = "fiat".to_string();
            }
        });
    }

    fn primary_currency(&self) -> String {
        self.dashboard
            .as_ref()
            .and_then(|snapshot| snapshot.balances_by_currency.keys().next().cloned())
            .unwrap_or_else(|| "SATS".to_string())
    }

    fn month_transactions(&self, start: i64, end: i64) -> Vec<Transaction> {
        self.transactions
            .iter()
            .filter(|tx| tx.created_at >= start && tx.created_at < end)
            .cloned()
            .collect()
    }

    fn month_totals(
        &self,
        txs: &[Transaction],
        primary: &str,
    ) -> (f64, f64, f64, f64, f64) {
        let scoped = txs
            .iter()
            .filter(|tx| tx.unit.code().eq_ignore_ascii_case(primary));
        let mut income = 0.0;
        let mut spending = 0.0;
        let mut invested = 0.0;
        let mut returned = 0.0;
        for tx in scoped {
            match tx.tx_type {
                TxType::Income => income += tx.amount,
                TxType::Expense => spending += tx.amount,
                TxType::Investment => invested += tx.amount,
                TxType::InvestmentReturn => returned += tx.amount,
                _ => {}
            }
        }
        (income, spending, invested, returned, income - spending)
    }

    fn month_nav_ui(&mut self, ui: &mut egui::Ui) {
        let palette = pz();
        pz_card_frame().show(ui, |ui| {
            ui.horizontal(|ui| {
                if pz_unit_button(ui, "‹", false).clicked() {
                    self.tx_month = shift_month(self.tx_month, -1);
                }
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if pz_unit_button(ui, "›", false).clicked() {
                        self.tx_month = shift_month(self.tx_month, 1);
                    }
                    ui.with_layout(egui::Layout::centered_and_justified(
                        egui::Direction::LeftToRight,
                    ), |ui| {
                        ui.label(
                            RichText::new(month_label(self.tx_month))
                                .size(15.0)
                                .strong()
                                .color(palette.text),
                        );
                    });
                });
            });
        });
    }

    fn month_overview_ui(&self, ui: &mut egui::Ui, txs: &[Transaction], primary: &str) {
        let palette = pz();
        let (income, spending, invested, returned, net) = self.month_totals(txs, primary);
        let is_sats = primary.eq_ignore_ascii_case("SATS");
        let income_fiat = if is_sats { self.fiat_text(income) } else { None };
        let expense_fiat = if is_sats { self.fiat_text(spending) } else { None };
        let net_fiat = if is_sats { self.fiat_text(net.abs()) } else { None };
        ui.columns(2, |cols| {
            pz_stat_fiat(
                &mut cols[0],
                "in · this month",
                income,
                income_fiat.as_deref(),
                palette.income,
            );
            pz_stat_fiat(
                &mut cols[1],
                "out · this month",
                spending,
                expense_fiat.as_deref(),
                palette.expense,
            );
        });
        ui.add_space(6.0);
        ui.columns(2, |cols| {
            pz_stat_fiat(
                &mut cols[0],
                "invested · this month",
                invested,
                None,
                palette.income,
            );
            pz_stat_fiat(
                &mut cols[1],
                "net cash flow",
                net.abs(),
                net_fiat.as_deref(),
                if net >= 0.0 { palette.income } else { palette.expense },
            );
        });
        ui.add_space(6.0);
        pz_card_frame().show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new(format!("{}", txs.len()))
                        .size(18.0)
                        .strong()
                        .color(palette.text),
                );
                ui.label(
                    RichText::new("transactions")
                        .size(11.0)
                        .color(palette.muted),
                );
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if returned > 0.0 {
                        ui.label(
                            RichText::new(format!("returned {}", fmt_num(returned)))
                                .size(10.0)
                                .color(palette.muted),
                        );
                    }
                });
            });
        });
    }

    fn split_card_ui(&self, ui: &mut egui::Ui, txs: &[Transaction], primary: &str) {
        let palette = pz();
        let (income, spending, _, _, _) = self.month_totals(txs, primary);
        let total = income + spending;
        let fraction = if total > 0.0 {
            (income / total).clamp(0.0, 1.0) as f32
        } else {
            0.5
        };
        pz_card_frame().show(ui, |ui| {
            ui.label(
                RichText::new("Income vs spending")
                    .size(13.0)
                    .strong()
                    .color(palette.text),
            );
            let (rect, _) = ui.allocate_exact_size(
                egui::vec2(ui.available_width(), 10.0),
                egui::Sense::hover(),
            );
            let split = rect.left() + rect.width() * fraction;
            ui.painter().rect_filled(
                egui::Rect::from_min_max(rect.min, egui::pos2(split, rect.max.y)),
                5.0,
                palette.income,
            );
            ui.painter().rect_filled(
                egui::Rect::from_min_max(egui::pos2(split, rect.min.y), rect.max),
                5.0,
                palette.expense,
            );
            ui.horizontal(|ui| {
                ui.label(RichText::new("in").size(10.5).color(palette.muted));
                ui.label(
                    RichText::new(format!("+{}", fmt_num(income)))
                        .size(10.5)
                        .strong()
                        .color(palette.income),
                );
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    ui.label(
                        RichText::new(format!("-{}", fmt_num(spending)))
                            .size(10.5)
                            .strong()
                            .color(palette.expense),
                    );
                    ui.label(RichText::new("out").size(10.5).color(palette.muted));
                });
            });
        });
    }

    fn donut_card_ui(&self, ui: &mut egui::Ui, txs: &[Transaction], primary: &str) {
        let palette = pz();
        let mut buckets: std::collections::BTreeMap<String, f64> = Default::default();
        for tx in txs {
            if tx.tx_type == TxType::Expense && tx.unit.code().eq_ignore_ascii_case(primary) {
                let key = tx
                    .category
                    .clone()
                    .filter(|value| !value.is_empty())
                    .unwrap_or_else(|| "uncategorized".to_string());
                *buckets.entry(key).or_default() += tx.amount;
            }
        }
        let mut slices: Vec<(String, Color32, f64)> = buckets
            .into_iter()
            .map(|(id, amount)| {
                let category = self.categories.iter().find(|category| category.id == id);
                (
                    category
                        .map(|category| category.name.clone())
                        .unwrap_or_else(|| {
                            if id == "uncategorized" {
                                "Uncategorized".to_string()
                            } else {
                                id
                            }
                        }),
                    category
                        .map(|category| parse_hex_color(&category.color))
                        .unwrap_or(palette.accent),
                    amount,
                )
            })
            .collect();
        slices.sort_by(|a, b| b.2.partial_cmp(&a.2).unwrap_or(std::cmp::Ordering::Equal));
        if slices.len() > 5 {
            let rest: f64 = slices.drain(5..).map(|slice| slice.2).sum();
            slices.push(("Other".to_string(), palette.text2, rest));
        }
        let total: f64 = slices.iter().map(|slice| slice.2).sum();
        pz_card_frame().show(ui, |ui| {
            ui.label(
                RichText::new("Where the sats went")
                    .size(13.0)
                    .strong()
                    .color(palette.text),
            );
            if total <= 0.0 {
                ui.label(
                    RichText::new("No spending this month yet.")
                        .size(11.0)
                        .color(palette.muted),
                );
                return;
            }
            ui.horizontal(|ui| {
                pz_donut(ui, &slices, total);
                ui.add_space(8.0);
                ui.vertical(|ui| {
                    for (name, color, amount) in &slices {
                        ui.horizontal(|ui| {
                            let (dot, _) = ui
                                .allocate_exact_size(egui::vec2(8.0, 8.0), egui::Sense::hover());
                            ui.painter().rect_filled(dot, 2.0, *color);
                            ui.label(RichText::new(name).size(10.5).color(palette.text2));
                            ui.with_layout(
                                egui::Layout::right_to_left(egui::Align::Center),
                                |ui| {
                                    ui.label(
                                        RichText::new(format!(
                                            "{:.0}%",
                                            amount / total * 100.0
                                        ))
                                        .size(9.5)
                                        .color(palette.muted),
                                    );
                                    ui.label(
                                        RichText::new(fmt_num(*amount))
                                            .size(10.5)
                                            .strong()
                                            .color(palette.text),
                                    );
                                },
                            );
                        });
                    }
                });
            });
        });
    }

    fn budgets_card_ui(&self, ui: &mut egui::Ui) {
        let palette = pz();
        pz_card_frame().show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new("Budgets")
                        .size(13.0)
                        .strong()
                        .color(palette.text),
                );
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    ui.label(
                        RichText::new(format!("{}", self.budgets.len()))
                            .size(10.0)
                            .color(palette.muted),
                    );
                });
            });
            if self.budgets.is_empty() {
                ui.label(
                    RichText::new("No budgets yet. Set monthly limits in Budgets.")
                        .size(11.0)
                        .color(palette.muted),
                );
                return;
            }
            for budget in self.budgets.iter().take(4) {
                let progress = self
                    .budget_progress
                    .iter()
                    .find(|progress| progress.budget_id == budget.id);
                let name = self
                    .categories
                    .iter()
                    .find(|category| category.id == budget.category_id)
                    .map(|category| category.name.clone())
                    .unwrap_or_else(|| budget.name.clone());
                let limit = progress
                    .map(|progress| progress.limit)
                    .filter(|limit| *limit > 0.0)
                    .unwrap_or(budget.amount);
                let spent = progress.map(|progress| progress.spent).unwrap_or(0.0);
                let percentage = progress
                    .map(|progress| progress.percentage / 100.0)
                    .unwrap_or(0.0)
                    .clamp(0.0, 1.0) as f32;
                let health = progress.map(|progress| progress.health);
                let tint = match health {
                    Some(BudgetHealth::Danger) | Some(BudgetHealth::OverBudget) => {
                        palette.expense
                    }
                    Some(BudgetHealth::Warning) => palette.zap,
                    _ => palette.accent,
                };
                ui.horizontal(|ui| {
                    ui.label(RichText::new(name).size(11.0).color(palette.text2));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(
                            RichText::new(format!(
                                "{} / {}",
                                fmt_num(spent),
                                fmt_num(limit)
                            ))
                            .size(10.0)
                            .strong()
                            .color(tint),
                        );
                    });
                });
                ui.add(
                    egui::ProgressBar::new(percentage)
                        .desired_height(7.0)
                        .fill(tint),
                );
            }
        });
    }

    fn tab_transactions(&mut self, ui: &mut egui::Ui) {
        let palette = pz();
        let month_end = shift_month(self.tx_month, 1);
        let month_txs_all = self.month_transactions(self.tx_month, month_end);
        let primary = self.primary_currency();
        ui.horizontal(|ui| {
            ui.vertical(|ui| {
                ui.label(
                    RichText::new("LEDGER")
                        .size(10.0)
                        .strong()
                        .color(palette.accent),
                );
                ui.label(RichText::new("Transactions").size(24.0).strong().color(palette.text));
                ui.label(
                    RichText::new(format!("{} entries", month_txs_all.len()))
                        .size(11.0)
                        .color(palette.muted),
                );
            });
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                self.unit_toggle_ui(ui);
            });
        });
        ui.add_space(pz_gap());

        self.month_nav_ui(ui);
        ui.add_space(pz_gap());

        if !month_txs_all.is_empty() {
            self.month_overview_ui(ui, &month_txs_all, &primary);
            ui.add_space(pz_gap());
            self.split_card_ui(ui, &month_txs_all, &primary);
            ui.add_space(pz_gap());
            self.donut_card_ui(ui, &month_txs_all, &primary);
            ui.add_space(pz_gap());
            self.budgets_card_ui(ui);
            ui.add_space(pz_gap());
        }

        self.tx_filters(ui);

        let txs: Vec<Transaction> = self
            .transactions
            .iter()
            .filter(|tx| tx.created_at >= self.tx_month && tx.created_at < month_end)
            .cloned()
            .collect();
        let accounts = self.accounts.clone();
        let assets = self.assets.clone();
        let categories = self.categories.clone();
        let mut edit: Option<Transaction> = None;
        let mut delete: Option<String> = None;

        if txs.is_empty() {
            ui.label(
                RichText::new("No transactions match the current filters")
                    .size(11.5)
                    .color(palette.muted),
            );
        } else {
            for tx in &txs {
                let color = tx_type_color(tx.tx_type);
                let account_id = tx
                    .account_id
                    .clone()
                    .or_else(|| tx.from_account_id.clone())
                    .or_else(|| tx.to_account_id.clone())
                    .unwrap_or_default();
                let account = account_label(&accounts, &account_id);
                let category = tx
                    .category
                    .as_deref()
                    .map(|id| category_label(&categories, id))
                    .unwrap_or_else(|| "—".to_string());
                let asset = tx
                    .asset_id
                    .as_deref()
                    .map(|id| asset_label(&assets, id))
                    .unwrap_or_else(|| "—".to_string());
                let title = tx
                    .description
                    .clone()
                    .filter(|title| !title.is_empty())
                    .unwrap_or_else(|| tx_type_label(tx.tx_type).to_string());
                let normalized_title = title.to_lowercase();
                let mut subtitle_parts: Vec<String> = Vec::new();
                let type_label = tx_type_label(tx.tx_type).to_string();
                if type_label.to_lowercase() != normalized_title {
                    subtitle_parts.push(type_label);
                }
                if category != "—" && category.to_lowercase() != normalized_title {
                    subtitle_parts.push(category);
                }
                if account != "—" && account.to_lowercase() != normalized_title {
                    subtitle_parts.push(account);
                }
                if asset != "—" {
                    subtitle_parts.push(asset);
                }
                subtitle_parts.push(format_date(tx.created_at));
                let subtitle = subtitle_parts.join(" · ");
                let (primary, secondary) = self.tx_amount_display(tx);

                egui::Frame::NONE
                    .fill(palette.surface)
                    .stroke(egui::Stroke::new(1.0_f32, palette.border_soft))
                    .corner_radius(egui::CornerRadius::same(14))
                    .inner_margin(egui::Margin::symmetric(12, 10))
                    .show(ui, |ui| {
                        ui.horizontal(|ui| {
                            let (bar, _) = ui.allocate_exact_size(
                                egui::vec2(3.0, 34.0),
                                egui::Sense::hover(),
                            );
                            ui.painter()
                                .rect_filled(bar, egui::CornerRadius::same(2), color);
                            ui.add_space(6.0);
                            ui.vertical(|ui| {
                                ui.label(RichText::new(&title).size(13.5).strong().color(palette.text));
                                ui.label(RichText::new(&subtitle).size(10.5).color(palette.muted));
                            });
                            ui.with_layout(
                                egui::Layout::right_to_left(egui::Align::Center),
                                |ui| {
                                    ui.vertical(|ui| {
                                        ui.label(
                                            RichText::new(&primary)
                                                .size(13.0)
                                                .strong()
                                                .color(color),
                                        );
                                        if let Some(secondary) = &secondary {
                                            ui.label(
                                                RichText::new(secondary)
                                                    .size(10.0)
                                                    .color(palette.muted),
                                            );
                                        }
                                    });
                                    if ui.small_button("Edit").clicked() {
                                        edit = Some(tx.clone());
                                    }
                                    if ui.small_button("Delete").clicked() {
                                        delete = Some(tx.id.clone());
                                    }
                                },
                            );
                        });
                    });
                ui.add_space(6.0);
            }
        }

        if let Some(tx) = edit {
            self.edit_transaction(&tx);
        }
        if let Some(id) = delete {
            self.request_delete(DeleteKind::Transaction, id);
        }

        self.tx_form_ui(ui);

        ui.add_space(8.0);
        ui.collapsing("Create account", |ui| self.quick_account_ui(ui));
        ui.collapsing("Create asset", |ui| self.quick_asset_ui(ui));
    }

    fn tx_filters(&mut self, ui: &mut egui::Ui) {
        let categories = self.categories.clone();
        let mut changed = false;
        ui.horizontal_wrapped(|ui| {
            ui.label("Type:");
            egui::ComboBox::from_id_salt("tx_filter_type")
                .selected_text(if self.tx_filter_type == "all" {
                    "All".to_string()
                } else {
                    self.tx_filter_type.clone()
                })
                .show_ui(ui, |ui| {
                    for option in [
                        "all",
                        "income",
                        "expense",
                        "transfer",
                        "investment",
                        "investment_return",
                        "adjustment",
                    ] {
                        if ui
                            .selectable_value(&mut self.tx_filter_type, option.to_string(), option)
                            .changed()
                        {
                            changed = true;
                        }
                    }
                });
            ui.separator();
            ui.label("Category:");
            let selected = if self.tx_filter_category.is_empty() {
                "All".to_string()
            } else {
                category_label(&categories, &self.tx_filter_category)
            };
            egui::ComboBox::from_id_salt("tx_filter_category")
                .selected_text(selected)
                .show_ui(ui, |ui| {
                    if ui
                        .selectable_value(
                            &mut self.tx_filter_category,
                            String::new(),
                            "All categories",
                        )
                        .changed()
                    {
                        changed = true;
                    }
                    for category in &categories {
                        if ui
                            .selectable_value(
                                &mut self.tx_filter_category,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            )
                            .changed()
                        {
                            changed = true;
                        }
                    }
                });
        });
        if changed {
            self.refresh_transactions();
        }
    }

    fn tx_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.tx_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit transaction"
        } else {
            "New transaction"
        });

        let accounts = self.accounts.clone();
        let assets = self.assets.clone();
        let categories = self.categories.clone();
        let price_currency = self.price_currency.trim().to_uppercase();
        let selected_acct_currency = accounts
            .iter()
            .find(|a| a.id == self.tx_form.account_id)
            .map(|a| a.currency.code().to_uppercase())
            .filter(|c| !c.is_empty() && c != "SATS" && c != "BTC");
        let editor_fiat_code = selected_acct_currency.unwrap_or_else(|| price_currency.clone());
        let fiat_rate = self.rate_for(&editor_fiat_code);
        let palette = pz();
        let form = &mut self.tx_form;
        egui::Grid::new("tx_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Type");
                egui::ComboBox::from_id_salt("tx_form_type")
                    .selected_text(tx_type_label(form.tx_type))
                    .show_ui(ui, |ui| {
                        for option in TX_TYPES {
                            ui.selectable_value(&mut form.tx_type, option, tx_type_label(option));
                        }
                    });
                ui.end_row();

                let show_unit_toggle = matches!(form.tx_type, TxType::Income | TxType::Expense)
                    && fiat_rate > 0.0;
                ui.label("Amount");
                ui.vertical(|ui| {
                    ui.horizontal(|ui| {
                        ui.text_edit_singleline(&mut form.amount);
                        if show_unit_toggle {
                            let is_fiat = !form.unit.eq_ignore_ascii_case("SATS");
                            if pz_unit_button(ui, "sats", !is_fiat).clicked() && is_fiat {
                                let value = form.amount.replace(',', "").trim().parse::<f64>().unwrap_or(0.0);
                                if value > 0.0 {
                                    form.amount =
                                        format!("{:.0}", value / fiat_rate * 100_000_000.0);
                                }
                                form.unit = "SATS".to_string();
                            }
                            if pz_unit_button(ui, &editor_fiat_code, is_fiat).clicked() && !is_fiat {
                                let value = form.amount.replace(',', "").trim().parse::<f64>().unwrap_or(0.0);
                                if value > 0.0 {
                                    form.amount =
                                        fmt_fiat(value / 100_000_000.0 * fiat_rate, &editor_fiat_code);
                                }
                                form.unit = editor_fiat_code.clone();
                            }
                        }
                    });
                    if show_unit_toggle {
                        let parsed = form.amount.replace(',', "").trim().parse::<f64>().unwrap_or(0.0);
                        if parsed > 0.0 {
                            let is_fiat = !form.unit.eq_ignore_ascii_case("SATS");
                            let sats = if is_fiat {
                                (parsed / fiat_rate) * 100_000_000.0
                            } else {
                                parsed
                            };
                            let fiat = if is_fiat {
                                parsed
                            } else {
                                (parsed / 100_000_000.0) * fiat_rate
                            };
                            ui.label(
                                RichText::new(format!(
                                    "{} sats ~ {} {}",
                                    fmt_num(sats),
                                    fmt_fiat(fiat, &editor_fiat_code),
                                    editor_fiat_code
                                ))
                                .monospace()
                                .size(11.5)
                                .color(palette.zap),
                            );
                        }
                    }
                });
                ui.end_row();

                if !show_unit_toggle {
                    ui.label("Unit");
                    egui::ComboBox::from_id_salt("tx_form_unit")
                        .selected_text(form.unit.clone())
                        .show_ui(ui, |ui| {
                            for currency in CURRENCIES {
                                ui.selectable_value(&mut form.unit, currency.to_string(), currency);
                            }
                        });
                    ui.end_row();
                }

                ui.label("Date (YYYY-MM-DD)");
                ui.text_edit_singleline(&mut form.date);
                ui.end_row();

                ui.label("Description");
                ui.text_edit_singleline(&mut form.description);
                ui.end_row();

                ui.label("Category");
                ui.horizontal_wrapped(|ui| {
                    if pz_unit_button(ui, "None", form.category.is_empty()).clicked() {
                        form.category.clear();
                    }
                    for category in &categories {
                        let label = if category.icon.is_empty() {
                            category.name.clone()
                        } else {
                            format!("{} {}", category.icon, category.name)
                        };
                        if pz_unit_button(ui, &label, form.category == category.id).clicked() {
                            form.category = category.id.clone();
                        }
                    }
                });
                ui.end_row();

                match form.tx_type {
                    TxType::Income | TxType::Expense | TxType::Adjustment => {
                        ui.label("Account");
                        egui::ComboBox::from_id_salt("tx_form_account")
                            .selected_text(account_label(&accounts, &form.account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        if form.tx_type == TxType::Adjustment {
                            ui.label("Direction");
                            ui.checkbox(&mut form.direction_in, "Cash in");
                            ui.end_row();
                        }
                    }
                    TxType::Transfer => {
                        ui.label("From account");
                        egui::ComboBox::from_id_salt("tx_form_from")
                            .selected_text(account_label(&accounts, &form.from_account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.from_account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.from_account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("To account");
                        egui::ComboBox::from_id_salt("tx_form_to")
                            .selected_text(account_label(&accounts, &form.to_account_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.to_account_id, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        &mut form.to_account_id,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                    }
                    TxType::Investment | TxType::InvestmentReturn => {
                        let account_field = if form.tx_type == TxType::Investment {
                            "From account"
                        } else {
                            "To account"
                        };
                        ui.label(account_field);
                        let target = if form.tx_type == TxType::Investment {
                            &mut form.from_account_id
                        } else {
                            &mut form.to_account_id
                        };
                        egui::ComboBox::from_id_salt("tx_form_investment_account")
                            .selected_text(account_label(&accounts, target))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(target, String::new(), "—");
                                for account in &accounts {
                                    ui.selectable_value(
                                        target,
                                        account.id.clone(),
                                        format!("{} ({})", account.name, account.currency.code()),
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("Asset");
                        egui::ComboBox::from_id_salt("tx_form_asset")
                            .selected_text(asset_label(&assets, &form.asset_id))
                            .show_ui(ui, |ui| {
                                ui.selectable_value(&mut form.asset_id, String::new(), "—");
                                for asset in &assets {
                                    let label = if asset.symbol.is_empty() {
                                        asset.name.clone()
                                    } else {
                                        format!("{} ({})", asset.name, asset.symbol)
                                    };
                                    ui.selectable_value(
                                        &mut form.asset_id,
                                        asset.id.clone(),
                                        label,
                                    );
                                }
                            });
                        ui.end_row();
                        ui.label("Asset quantity");
                        ui.text_edit_singleline(&mut form.asset_quantity);
                        ui.end_row();
                    }
                }
            });

        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add transaction"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.tx_form = TxForm::default();
        }
        if save {
            self.save_tx_form();
        }
    }

    fn quick_account_ui(&mut self, ui: &mut egui::Ui) {
        let form = &mut self.quick_account;
        egui::Grid::new("quick_account_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Currency");
                egui::ComboBox::from_id_salt("quick_account_currency")
                    .selected_text(form.currency.clone())
                    .show_ui(ui, |ui| {
                        for currency in CURRENCIES {
                            ui.selectable_value(&mut form.currency, currency.to_string(), currency);
                        }
                    });
                ui.end_row();
                ui.label("Opening balance");
                ui.text_edit_singleline(&mut form.opening_balance);
                ui.end_row();
            });
        if ui.button("Create account").clicked() {
            self.save_quick_account();
        }
    }

    fn quick_asset_ui(&mut self, ui: &mut egui::Ui) {
        let form = &mut self.quick_asset;
        egui::Grid::new("quick_asset_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Subtype");
                egui::ComboBox::from_id_salt("quick_asset_subtype")
                    .selected_text(asset_subtype_label(form.subtype))
                    .show_ui(ui, |ui| {
                        for subtype in ASSET_SUBTYPES {
                            ui.selectable_value(
                                &mut form.subtype,
                                subtype,
                                asset_subtype_label(subtype),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Symbol");
                ui.text_edit_singleline(&mut form.symbol);
                ui.end_row();
            });
        if ui.button("Create asset").clicked() {
            self.save_quick_asset();
        }
    }

    // -- UI: Journal -------------------------------------------------------

    fn tab_journal(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Journal");
            egui::Frame::NONE
                .fill(pz().accent.gamma_multiply(0.12))
                .corner_radius(egui::CornerRadius::same(8))
                .inner_margin(egui::Margin::symmetric(6, 2))
                .show(ui, |ui| {
                    ui.label(
                        RichText::new("Private")
                            .size(11.0)
                            .strong()
                            .color(pz().accent),
                    );
                });
        });
        ui.separator();
        let tags = self.journal_tags.clone();
        let mut search_changed = false;
        let mut tag_changed = false;
        ui.horizontal_wrapped(|ui| {
            ui.label("Search:");
            if ui.text_edit_singleline(&mut self.journal_search).changed() {
                search_changed = true;
            }
            ui.separator();
            ui.label("Tag:");
            egui::ComboBox::from_id_salt("journal_tag_filter")
                .selected_text(if self.journal_tag.is_empty() {
                    "All".to_string()
                } else {
                    self.journal_tag.clone()
                })
                .show_ui(ui, |ui| {
                    if ui
                        .selectable_value(&mut self.journal_tag, String::new(), "All tags")
                        .changed()
                    {
                        tag_changed = true;
                    }
                    for (tag, count) in &tags {
                        if ui
                            .selectable_value(
                                &mut self.journal_tag,
                                tag.clone(),
                                format!("{tag} ({count})"),
                            )
                            .changed()
                        {
                            tag_changed = true;
                        }
                    }
                });
            if ui.button("Clear").clicked() {
                self.journal_search.clear();
                self.journal_tag.clear();
                search_changed = true;
            }
        });
        if search_changed || tag_changed {
            self.refresh_journal();
        }

        let entries = self.journal.clone();
        let mut edit: Option<JournalEntry> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("journal_table")
            .num_columns(5)
            .striped(true)
            .show(ui, |ui| {
                for header in ["Date", "Title", "Tags", "Mood", "Actions"] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for entry in &entries {
                    ui.label(format_secs(entry.created_at));
                    ui.label(if entry.title.is_empty() {
                        entry.text.chars().take(60).collect::<String>()
                    } else {
                        entry.title.clone()
                    });
                    ui.label(entry.tags.join(", "));
                    ui.label(
                        entry
                            .mood
                            .as_ref()
                            .map(mood_label)
                            .unwrap_or_else(|| "—".to_string()),
                    );
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(entry.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(entry.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if entries.is_empty() {
                    ui.label("No journal entries");
                    ui.end_row();
                }
            });

        if let Some(entry) = edit {
            self.edit_journal(&entry);
        }
        if let Some(id) = delete {
            self.request_delete(DeleteKind::Journal, id);
        }

        self.journal_form_ui(ui);
    }

    fn journal_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.journal_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit journal entry"
        } else {
            "New journal entry"
        });
        let form = &mut self.journal_form;
        egui::Grid::new("journal_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Text");
                ui.add(
                    egui::TextEdit::multiline(&mut form.text)
                        .desired_rows(5)
                        .desired_width(420.0),
                );
                ui.end_row();
                ui.label("Tags (comma separated)");
                ui.text_edit_singleline(&mut form.tags);
                ui.end_row();
                ui.label("Mood");
                egui::ComboBox::from_id_salt("journal_form_mood")
                    .selected_text(form.mood.clone())
                    .show_ui(ui, |ui| {
                        for mood in MOODS {
                            ui.selectable_value(&mut form.mood, mood.to_string(), mood);
                        }
                    });
                ui.end_row();
            });
        ui.label(
            RichText::new("The first line becomes the entry title.")
                .size(11.0)
                .color(pz().muted),
        );
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add journal entry"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.journal_form = JournalForm::default();
        }
        if save {
            self.save_journal_form();
        }
    }

    // -- UI: Budgets -------------------------------------------------------

    fn tab_budgets(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Budgets");
            if ui.button("Refresh").clicked() {
                self.refresh_budgets();
            }
        });
        ui.separator();

        let budgets = self.budgets.clone();
        let progress = self.budget_progress.clone();
        let mut edit: Option<Budget> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("budget_table")
            .num_columns(6)
            .striped(true)
            .show(ui, |ui| {
                for header in [
                    "Name", "Category", "Period", "Amount", "Progress", "Actions",
                ] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for budget in &budgets {
                    ui.label(&budget.name);
                    ui.label(category_label(&self.categories, &budget.category_id));
                    ui.label(budget_period_label(budget.period));
                    ui.monospace(format!("{:.2}", budget.amount));
                    if let Some(state) = progress.iter().find(|p| p.budget_id == budget.id) {
                        ui.vertical(|ui| {
                            let fraction = (state.percentage / 100.0).clamp(0.0, 1.0) as f32;
                            ui.add(
                                egui::ProgressBar::new(fraction)
                                    .fill(health_color(state.health))
                                    .text(format!(
                                        "{:.0}% · {:.2}/{:.2} ({})",
                                        state.percentage,
                                        state.spent,
                                        state.limit,
                                        health_label(state.health)
                                    )),
                            );
                        });
                    } else {
                        ui.label("inactive");
                    }
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(budget.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(budget.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if budgets.is_empty() {
                    ui.label("No budgets yet");
                    ui.end_row();
                }
            });

        if let Some(budget) = edit {
            self.edit_budget(&budget);
        }
        if let Some(id) = delete {
            self.request_delete(DeleteKind::Budget, id);
        }

        if !self.budget_alerts.is_empty() {
            ui.add_space(8.0);
            ui.heading("Alerts");
            for alert in self.budget_alerts.clone() {
                let name = self
                    .budgets
                    .iter()
                    .find(|b| b.id == alert.budget_id)
                    .map(|b| b.name.clone())
                    .unwrap_or_else(|| alert.budget_id.clone());
                ui.colored_label(
                    health_color(alert.health),
                    format!(
                        "{} · {} · {:.0}%",
                        name,
                        health_label(alert.health),
                        alert.percentage
                    ),
                );
            }
        }

        self.budget_form_ui(ui);
    }

    fn budget_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.budget_form.editing_id.is_some();
        ui.heading(if editing { "Edit budget" } else { "New budget" });
        let categories = self.categories.clone();
        let form = &mut self.budget_form;
        egui::Grid::new("budget_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Category");
                egui::ComboBox::from_id_salt("budget_form_category")
                    .selected_text(category_label(&categories, &form.category_id))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut form.category_id, String::new(), "—");
                        for category in &categories {
                            ui.selectable_value(
                                &mut form.category_id,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Amount");
                ui.text_edit_singleline(&mut form.amount);
                ui.end_row();
                ui.label("Period");
                egui::ComboBox::from_id_salt("budget_form_period")
                    .selected_text(budget_period_label(form.period))
                    .show_ui(ui, |ui| {
                        for period in BUDGET_PERIODS {
                            ui.selectable_value(
                                &mut form.period,
                                period,
                                budget_period_label(period),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Alert threshold (0-1)");
                ui.text_edit_singleline(&mut form.alert_threshold);
                ui.end_row();
                ui.label("Start date");
                ui.text_edit_singleline(&mut form.start_date);
                ui.end_row();
                ui.label("End date (optional)");
                ui.text_edit_singleline(&mut form.end_date);
                ui.end_row();
                ui.label("Rollover");
                ui.checkbox(&mut form.rollover, "Carry unspent amount");
                ui.end_row();
                ui.label("Active");
                ui.checkbox(&mut form.is_active, "Enabled");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add budget"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.budget_form = BudgetForm::default();
        }
        if save {
            self.save_budget_form();
        }
    }

    // -- UI: Recurring -----------------------------------------------------

    fn tab_recurring(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.heading("Recurring");
            if ui.button("Refresh").clicked() {
                self.refresh_recurring();
            }
            if ui.button("Generate due now").clicked() {
                let result = self.core.generate_due_recurring(now_ms());
                match result {
                    Ok(count) => {
                        self.set_ok(format!("Generated {count} due transaction(s)"));
                        self.refresh_recurring();
                        self.refresh_transactions();
                        self.refresh_dashboard();
                        if count > 0 {
                            self.refresh_sync();
                            self.schedule_auto_flush();
                        }
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
        });
        ui.separator();

        if let Some(stats) = self.recurring_stats.clone() {
            ui.horizontal_wrapped(|ui| {
                ui.label(format!("Total: {}", stats.total));
                ui.separator();
                ui.label(format!("Active: {}", stats.active));
                ui.separator();
                ui.label(format!("Inactive: {}", stats.inactive));
                ui.separator();
                ui.label(format!("Upcoming (30d): {}", stats.upcoming30_days));
                ui.separator();
                ui.label(format!("Generated: {}", stats.total_generated));
                ui.separator();
                ui.label(format!("Monthly: {:.2}", stats.monthly_total));
                ui.separator();
                ui.label(format!("Yearly: {:.2}", stats.yearly_total));
            });
        }

        if !self.upcoming.is_empty() {
            ui.add_space(8.0);
            ui.heading("Upcoming (30 days)");
            for rule in self.upcoming.clone() {
                ui.label(format!(
                    "{} · {} · {} {}",
                    format_ms(rule.next_due),
                    rule.name,
                    fmt_num(rule.amount),
                    tx_type_label(rule.tx_type)
                ));
            }
        }

        ui.add_space(8.0);
        let rules = self.recurring.clone();
        let mut edit: Option<RecurringRule> = None;
        let mut delete: Option<String> = None;
        egui::Grid::new("recurring_table")
            .num_columns(7)
            .striped(true)
            .show(ui, |ui| {
                for header in [
                    "Name",
                    "Type",
                    "Amount",
                    "Frequency",
                    "Next due",
                    "Active",
                    "Actions",
                ] {
                    ui.label(RichText::new(header).strong());
                }
                ui.end_row();
                for rule in &rules {
                    ui.label(&rule.name);
                    ui.label(tx_type_label(rule.tx_type));
                    ui.monospace(fmt_num(rule.amount));
                    ui.label(format!(
                        "{}/{}",
                        frequency_label(rule.frequency),
                        rule.interval
                    ));
                    ui.label(format_ms(rule.next_due));
                    ui.label(if rule.is_active { "yes" } else { "no" });
                    ui.horizontal(|ui| {
                        if ui.small_button("Edit").clicked() {
                            edit = Some(rule.clone());
                        }
                        if ui.small_button("Delete").clicked() {
                            delete = Some(rule.id.clone());
                        }
                    });
                    ui.end_row();
                }
                if rules.is_empty() {
                    ui.label("No recurring rules");
                    ui.end_row();
                }
            });

        if let Some(rule) = edit {
            self.edit_recurring(&rule);
        }
        if let Some(id) = delete {
            self.request_delete(DeleteKind::Recurring, id);
        }

        self.recurring_form_ui(ui);
    }

    fn recurring_form_ui(&mut self, ui: &mut egui::Ui) {
        ui.add_space(8.0);
        ui.separator();
        let editing = self.recurring_form.editing_id.is_some();
        ui.heading(if editing {
            "Edit recurring rule"
        } else {
            "New recurring rule"
        });
        let categories = self.categories.clone();
        let form = &mut self.recurring_form;
        egui::Grid::new("recurring_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Description");
                ui.text_edit_singleline(&mut form.description);
                ui.end_row();
                ui.label("Amount");
                ui.text_edit_singleline(&mut form.amount);
                ui.end_row();
                ui.label("Type");
                egui::ComboBox::from_id_salt("recurring_form_type")
                    .selected_text(tx_type_label(form.tx_type))
                    .show_ui(ui, |ui| {
                        for option in [TxType::Income, TxType::Expense] {
                            ui.selectable_value(&mut form.tx_type, option, tx_type_label(option));
                        }
                    });
                ui.end_row();
                ui.label("Category");
                egui::ComboBox::from_id_salt("recurring_form_category")
                    .selected_text(category_label(&categories, &form.category_id))
                    .show_ui(ui, |ui| {
                        ui.selectable_value(&mut form.category_id, String::new(), "—");
                        for category in &categories {
                            ui.selectable_value(
                                &mut form.category_id,
                                category.id.clone(),
                                format!("{} {}", category.icon, category.name),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Frequency");
                egui::ComboBox::from_id_salt("recurring_form_frequency")
                    .selected_text(frequency_label(form.frequency))
                    .show_ui(ui, |ui| {
                        for frequency in RECURRING_FREQUENCIES {
                            ui.selectable_value(
                                &mut form.frequency,
                                frequency,
                                frequency_label(frequency),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Interval");
                ui.text_edit_singleline(&mut form.interval);
                ui.end_row();
                ui.label("Start date");
                ui.text_edit_singleline(&mut form.start_date);
                ui.end_row();
                ui.label("End date (optional)");
                ui.text_edit_singleline(&mut form.end_date);
                ui.end_row();
                ui.label("Count (optional)");
                ui.text_edit_singleline(&mut form.count);
                ui.end_row();
                ui.label("Active");
                ui.checkbox(&mut form.is_active, "Enabled");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save changes"
                } else {
                    "Add recurring rule"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.recurring_form = RecurringForm::default();
        }
        if save {
            self.save_recurring_form();
        }
    }

    // -- UI: Assistant -----------------------------------------------------

    fn ai_authenticated(&self) -> bool {
        self.sync.as_ref().map(|s| s.authenticated).unwrap_or(false)
    }

    fn ai_context(&self) -> String {
        format!(
            "App: PocketZap (local-first personal finance journal).\nToday: {}.\nNever ask for nsec/private keys. Tools are read-only; propose_transaction is a draft.",
            format_date(now_ms())
        )
    }

    fn ai_access(&mut self) -> Option<String> {
        if !self.ai_authenticated() {
            self.ai_error = Some("Connect a Nostr identity to use the assistant.".to_string());
            return None;
        }
        match self.ai_client.ensure_access(&self.core) {
            Ok(access) => {
                self.ai_connected = true;
                self.ai_error = None;
                Some(access)
            }
            Err(error) => {
                self.ai_error = Some(error);
                None
            }
        }
    }

    fn tab_assistant(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            ui.vertical(|ui| {
                ui.label(
                    RichText::new("ASSISTANT")
                        .size(10.0)
                        .strong()
                        .color(pz().accent),
                );
                ui.heading("Private AI over your ledger");
                ui.label(
                    RichText::new("Only tool aggregates and short journal snippets leave this device.")
                        .size(11.0)
                        .color(pz().muted),
                );
            });
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if ui.button("Top up").clicked() {
                    self.open_ai_topup();
                }
                if let Some(balance) = &self.ai_balance {
                    ui.label(
                        RichText::new(format!("{balance} credits"))
                            .size(11.0)
                            .strong()
                            .color(pz().zap),
                    );
                }
            });
        });
        ui.add_space(8.0);

        if let Some(error) = &self.ai_error {
            ui.colored_label(pz().expense, RichText::new(error).size(11.0));
            ui.add_space(4.0);
        }

        if !self.ai_authenticated() {
            pz_card_frame().show(ui, |ui| {
                pz_section(ui, "Connect to use the assistant", "Nostr sign-in required", None);
                ui.label(
                    RichText::new(
                        "Sign in with Nostr first. The assistant authenticates with your key and only receives local aggregates.",
                    )
                    .size(11.5)
                    .color(pz().text2),
                );
            });
            return;
        }

        pz_card_frame().show(ui, |ui| {
            egui::ScrollArea::vertical()
                .id_salt("ai_thread")
                .max_height(440.0)
                .stick_to_bottom(true)
                .show(ui, |ui| {
                    if self.ai_messages.is_empty() {
                        ui.label(
                            RichText::new("Ask your money anything")
                                .size(17.0)
                                .strong()
                                .color(pz().text),
                        );
                        ui.label(
                            RichText::new(
                                "Try: How are my budgets doing this month? · Where did my money go? · How many sats did I zap?",
                            )
                            .size(11.0)
                            .color(pz().muted),
                        );
                        ui.add_space(6.0);
                    }

                    let mut save_index: Option<usize> = None;
                    let mut discard_index: Option<usize> = None;
                    for (index, message) in self.ai_messages.iter().enumerate() {
                        match message.role {
                            AiRole::User => {
                                ui.with_layout(
                                    egui::Layout::right_to_left(egui::Align::TOP),
                                    |ui| {
                                        if let Some(name) = &message.image_name {
                                            pz_badge(ui, &format!("🖼 {name}"), pz().accent);
                                        }
                                        pz_badge(ui, &message.text, pz().accent);
                                    },
                                );
                            }
                            AiRole::Assistant => {
                                egui::Frame::NONE
                                    .fill(pz().surface2)
                                    .stroke(egui::Stroke::new(1.0_f32, pz().border_soft))
                                    .corner_radius(egui::CornerRadius::same(12))
                                    .inner_margin(egui::Margin::symmetric(12, 9))
                                    .show(ui, |ui| {
                                        if message.streaming && message.text.is_empty() {
                                            ui.label(
                                                RichText::new("Thinking…")
                                                    .size(11.5)
                                                    .color(pz().muted),
                                            );
                                        } else {
                                            render_markdown_egui(
                                                ui,
                                                &message.text,
                                                message.streaming,
                                            );
                                        }
                                    });
                            }
                            AiRole::Tool => {
                                ui.label(
                                    RichText::new(format!(
                                        "⚡ {}",
                                        ai_tool_label(message.tool_name.as_deref())
                                    ))
                                    .size(10.0)
                                    .color(pz().muted),
                                );
                            }
                            AiRole::Proposal => {
                                if let Some(draft) = &message.draft {
                                    pz_card_frame().show(ui, |ui| {
                                        ui.label(
                                            RichText::new("TRANSACTION DRAFT")
                                                .size(9.5)
                                                .strong()
                                                .color(pz().accent),
                                        );
                                        ui.label(
                                            RichText::new(format!(
                                                "{} {}",
                                                draft.amount, draft.currency
                                            ))
                                            .size(19.0)
                                            .strong()
                                            .color(pz().text),
                                        );
                                        if let Some(category) = &draft.category {
                                            ui.label(
                                                RichText::new(format!("Category: {category}"))
                                                    .size(10.5)
                                                    .color(pz().text2),
                                            );
                                        }
                                        if let Some(note) = &draft.note {
                                            ui.label(
                                                RichText::new(note).size(10.5).color(pz().text2),
                                            );
                                        }
                                        if message.saved {
                                            ui.colored_label(
                                                pz().income,
                                                RichText::new("Saved as an expense").size(10.5),
                                            );
                                        } else {
                                            ui.horizontal(|ui| {
                                                if ui.button("Save as expense").clicked() {
                                                    save_index = Some(index);
                                                }
                                                if ui.button("Discard").clicked() {
                                                    discard_index = Some(index);
                                                }
                                            });
                                        }
                                    });
                                }
                            }
                        }
                        ui.add_space(5.0);
                    }
                    if let Some(index) = save_index {
                        self.save_ai_draft(index);
                    }
                    if let Some(index) = discard_index {
                        self.ai_messages.remove(index);
                    }
                });

            ui.separator();
            let mut remove_attachment = false;
            let mut attach_requested = false;
            let mut dictation_requested = false;
            let mut send_requested = false;
            let mut stop_requested = false;
            egui::Frame::NONE
                .fill(pz().surface)
                .stroke(egui::Stroke::new(1.5_f32, pz().accent))
                .corner_radius(egui::CornerRadius::same(20))
                .inner_margin(egui::Margin::same(10))
                .show(ui, |ui| {
                    if let Some(attachment) = &self.ai_attachment {
                        ui.horizontal(|ui| {
                            ui.label(
                                RichText::new(format!("🖼 {}", attachment.name))
                                    .size(10.5)
                                    .color(pz().text2),
                            );
                            if ui.small_button("✕").on_hover_text("Remove image").clicked() {
                                remove_attachment = true;
                            }
                        });
                    }
                    ui.add(
                        egui::TextEdit::multiline(&mut self.ai_input)
                            .frame(false)
                            .desired_rows(1)
                            .hint_text("Ask about budgets, spending, zaps or journal notes…"),
                    );
                    ui.horizontal(|ui| {
                        if ui
                            .button(RichText::new("🖼").size(16.0))
                            .on_hover_text("Attach image")
                            .clicked()
                        {
                            attach_requested = true;
                        }
                        let dictation_label = if self.ai_recording {
                            "⏹"
                        } else if self.ai_transcribing {
                            "…"
                        } else {
                            "🎙"
                        };
                        if ui
                            .add_enabled(
                                !self.ai_transcribing,
                                egui::Button::new(RichText::new(dictation_label).size(16.0)),
                            )
                            .on_hover_text(if self.ai_recording {
                                "Stop recording"
                            } else {
                                "Voice input (local Whisper)"
                            })
                            .clicked()
                        {
                            dictation_requested = true;
                        }
                        if let Some(status) = &self.ai_dictation_status {
                            ui.label(RichText::new(status).size(9.5).color(pz().muted));
                        }
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if self.ai_busy {
                                if ui.button("Stop").clicked() {
                                    stop_requested = true;
                                }
                            } else {
                                let can_send =
                                    !self.ai_input.trim().is_empty() || self.ai_attachment.is_some();
                                if ui
                                    .add_enabled(
                                        can_send,
                                        egui::Button::new(RichText::new("↑").size(18.0))
                                            .min_size(egui::vec2(38.0, 32.0)),
                                    )
                                    .clicked()
                                {
                                    send_requested = true;
                                }
                            }
                        });
                    });
                });
            if remove_attachment {
                self.ai_attachment = None;
            }
            if attach_requested {
                self.attach_image();
            }
            if dictation_requested {
                self.toggle_dictation();
            }
            if stop_requested {
                self.ai_cancel.store(true, Ordering::Relaxed);
                self.ai_busy = false;
            }
            if send_requested {
                if self.ai_recording {
                    self.ai_dictation_stop.store(true, Ordering::Relaxed);
                    self.ai_recording = false;
                    self.ai_transcribing = false;
                    self.ai_dictation_status = None;
                    self.ai_dictation_rx = None;
                }
                let image = self.ai_attachment.take();
                let text = std::mem::take(&mut self.ai_input);
                self.ai_send(text, image);
            }
            ui.label(
                RichText::new("Zero-retention · aggregates only · no private keys")
                    .size(9.5)
                    .color(pz().muted),
            );
        });
    }

    fn attach_image(&mut self) {
        let Some(path) = rfd::FileDialog::new()
            .add_filter("Images", &["png", "jpg", "jpeg", "webp", "gif"])
            .pick_file()
        else {
            return;
        };
        match read_attachment(&path) {
            Ok(attachment) => {
                self.ai_attachment = Some(attachment);
                self.ai_error = None;
            }
            Err(error) => self.ai_error = Some(error),
        }
    }

    fn toggle_dictation(&mut self) {
        if self.ai_recording {
            self.ai_dictation_stop.store(true, Ordering::Relaxed);
            self.ai_recording = false;
            self.ai_transcribing = true;
            self.ai_dictation_status = Some("Transcribing…".to_string());
            return;
        }
        if self.ai_transcribing {
            return;
        }
        let stop = Arc::new(AtomicBool::new(false));
        self.ai_dictation_stop = stop.clone();
        let (sender, receiver) = mpsc::channel();
        self.ai_dictation_rx = Some(receiver);
        self.ai_recording = true;
        self.ai_transcribing = false;
        self.ai_dictation_status = Some("Listening… click the mic to stop.".to_string());
        dictation::start(stop, sender, self.appearance.lang.key().to_string());
    }

    fn pump_dictation_events(&mut self, ctx: &egui::Context) {
        let mut events = Vec::new();
        if let Some(receiver) = self.ai_dictation_rx.take() {
            while let Ok(event) = receiver.try_recv() {
                events.push(event);
            }
            self.ai_dictation_rx = Some(receiver);
        }
        let mut finished = false;
        for event in events {
            match event {
                DictationEvent::Status(status) => {
                    self.ai_dictation_status = Some(status);
                }
                DictationEvent::Transcript(text) => {
                    let text = text.trim();
                    if !text.is_empty() {
                        if !self.ai_input.trim().is_empty() {
                            self.ai_input.push(' ');
                        }
                        self.ai_input.push_str(text);
                    }
                    self.ai_recording = false;
                    self.ai_transcribing = false;
                    self.ai_dictation_status = None;
                    finished = true;
                }
                DictationEvent::Error(error) => {
                    self.ai_recording = false;
                    self.ai_transcribing = false;
                    self.ai_dictation_status = None;
                    self.ai_error = Some(error);
                    finished = true;
                }
            }
        }
        if finished {
            self.ai_dictation_rx = None;
        }
        if self.ai_recording || self.ai_transcribing {
            ctx.request_repaint_after(Duration::from_millis(100));
        }
    }

    fn ai_send(&mut self, text: String, image: Option<AiAttachment>) {
        let trimmed = text.trim();
        let prompt = if trimmed.is_empty() && image.is_some() {
            "What can you tell me from this image?".to_string()
        } else {
            trimmed.to_string()
        };
        if prompt.is_empty() || self.ai_busy {
            return;
        }
        if !self.ai_authenticated() {
            self.ai_error = Some("Connect a Nostr identity to use the assistant.".to_string());
            return;
        }
        self.ai_cancel.store(false, Ordering::Relaxed);
        self.ai_error = None;
        self.ai_messages.push(AiUiMessage {
            role: AiRole::User,
            text: prompt.clone(),
            tool_name: None,
            image_name: image.as_ref().map(|item| item.name.clone()),
            draft: None,
            streaming: false,
            saved: false,
        });
        let content = match image {
            Some(image) => serde_json::json!([
                { "type": "text", "text": prompt },
                { "type": "image_url", "image_url": { "url": image.data_url } },
            ]),
            None => serde_json::json!(prompt),
        };
        self.ai_history.push(serde_json::json!({
            "role": "user",
            "content": content,
        }));
        self.ai_messages.push(AiUiMessage {
            role: AiRole::Assistant,
            text: String::new(),
            tool_name: None,
            image_name: None,
            draft: None,
            streaming: true,
            saved: false,
        });
        self.ai_busy = true;
        self.start_ai_round();
    }

    fn start_ai_round(&mut self) {
        let Some(access) = self.ai_access() else {
            self.ai_busy = false;
            return;
        };
        let (sender, receiver) = mpsc::channel();
        self.ai_rx = Some(receiver);
        let client = self.ai_client.clone();
        let messages = self.ai_history.clone();
        let context = self.ai_context();
        let cancel = self.ai_cancel.clone();
        std::thread::spawn(move || {
            let delta_sender = sender.clone();
            let result = client.chat_stream(&access, &messages, &context, &cancel, |delta| {
                let _ = delta_sender.send(AiEvent::Delta(delta.to_string()));
            });
            let _ = sender.send(match result {
                Ok(reply) => AiEvent::Done(reply),
                Err(error) => AiEvent::Error(error),
            });
        });
    }

    fn pump_ai_events(&mut self, ctx: &egui::Context) {
        let mut events = Vec::new();
        if let Some(receiver) = self.ai_rx.take() {
            while let Ok(event) = receiver.try_recv() {
                events.push(event);
            }
            self.ai_rx = Some(receiver);
        }
        if let Some(receiver) = self.ai_topup_rx.take() {
            let mut topup_events = Vec::new();
            while let Ok(event) = receiver.try_recv() {
                topup_events.push(event);
            }
            self.ai_topup_rx = Some(receiver);
            events.extend(topup_events);
        }
        let mut clear_topup_rx = false;
        for event in events {
            match event {
                AiEvent::Delta(delta) => {
                    if let Some(message) = self
                        .ai_messages
                        .iter_mut()
                        .rev()
                        .find(|m| matches!(m.role, AiRole::Assistant) && m.streaming)
                    {
                        message.text.push_str(&delta);
                    }
                }
                AiEvent::Done(reply) => self.finish_ai_round(reply),
                AiEvent::Error(error) => {
                    self.ai_busy = false;
                    self.ai_rx = None;
                    if let Some(message) = self
                        .ai_messages
                        .iter_mut()
                        .rev()
                        .find(|m| matches!(m.role, AiRole::Assistant) && m.streaming)
                    {
                        message.streaming = false;
                        if message.text.is_empty() {
                            message.text = error.clone();
                        }
                    }
                    self.ai_error = Some(error);
                }
                AiEvent::TopupStatus(status) => {
                    if status == "paid" {
                        self.ai_topup_status = Some("Paid — credits added".to_string());
                        clear_topup_rx = true;
                    } else if status == "expired" {
                        self.ai_topup_status = Some("Invoice expired".to_string());
                        clear_topup_rx = true;
                    } else if status == "failed" {
                        self.ai_topup_status = Some("Payment failed".to_string());
                        clear_topup_rx = true;
                    } else if status == "Stopped" {
                        clear_topup_rx = true;
                    } else {
                        self.ai_topup_status = Some(status);
                        clear_topup_rx = true;
                    }
                }
                AiEvent::Balance(balance) => {
                    self.ai_balance = Some(balance);
                }
            }
        }
        if clear_topup_rx {
            self.ai_topup_rx = None;
        }
        if self.ai_busy || self.ai_topup_rx.is_some() {
            ctx.request_repaint_after(Duration::from_millis(60));
        }
    }

    fn finish_ai_round(&mut self, reply: ChatReply) {
        if let Some(message) = self
            .ai_messages
            .iter_mut()
            .rev()
            .find(|m| matches!(m.role, AiRole::Assistant) && m.streaming)
        {
            message.text = reply.text.clone();
            message.streaming = false;
        }

        if reply.tool_calls.is_empty() {
            self.ai_history.push(serde_json::json!({
                "role": "assistant",
                "content": reply.text,
            }));
            self.ai_busy = false;
            self.ai_rx = None;
            return;
        }

        if reply.text.is_empty() {
            if let Some(index) = self
                .ai_messages
                .iter()
                .rposition(|m| matches!(m.role, AiRole::Assistant) && !m.streaming && m.text.is_empty())
            {
                self.ai_messages.remove(index);
            }
        }

        let calls: Vec<serde_json::Value> = reply
            .tool_calls
            .iter()
            .map(|call| {
                serde_json::json!({
                    "id": call.id,
                    "name": call.name,
                    "arguments": call.arguments,
                })
            })
            .collect();
        self.ai_history.push(serde_json::json!({
            "role": "assistant",
            "content": reply.text,
            "toolCalls": calls,
        }));

        for call in reply.tool_calls {
            let outcome = self.execute_ai_tool(&call.name, &call.arguments);
            self.ai_history.push(serde_json::json!({
                "role": "tool",
                "toolCallId": call.id,
                "name": call.name,
                "content": outcome.to_string(),
            }));
            self.ai_messages.push(AiUiMessage {
                role: AiRole::Tool,
                text: String::new(),
                tool_name: Some(call.name.clone()),
                image_name: None,
                draft: None,
                streaming: false,
                saved: false,
            });
            if outcome.get("type").and_then(|v| v.as_str()) == Some("proposal") {
                if let Some(draft) = outcome.get("draft") {
                    self.ai_messages.push(AiUiMessage {
                        role: AiRole::Proposal,
                        text: String::new(),
                        tool_name: None,
                        image_name: None,
                        draft: Some(AiDraft {
                            amount: draft
                                .get("amount")
                                .map(|v| v.as_str().unwrap_or(&v.to_string()).to_string())
                                .unwrap_or_default(),
                            currency: draft
                                .get("currency")
                                .and_then(|v| v.as_str())
                                .unwrap_or("SAT")
                                .to_string(),
                            category: draft
                                .get("category")
                                .and_then(|v| v.as_str())
                                .map(str::to_string),
                            note: draft
                                .get("note")
                                .and_then(|v| v.as_str())
                                .map(str::to_string),
                        }),
                        streaming: false,
                        saved: false,
                    });
                }
            }
        }
        self.start_ai_round();
    }

    fn execute_ai_tool(&mut self, name: &str, arguments: &str) -> serde_json::Value {
        let args = serde_json::from_str::<serde_json::Value>(arguments).unwrap_or_default();
        let arg_str = |key: &str| args.get(key).and_then(|v| v.as_str()).map(str::to_string);
        match name {
            "get_monthly_budget_status" => {
                let (start, _end) = arg_str("month")
                    .and_then(|month| parse_date_ms(&format!("{month}-01")))
                    .map(month_bounds)
                    .unwrap_or_else(|| month_bounds(now_ms()));
                let budgets = self.core.list_budgets().unwrap_or_default();
                let progress = self.core.all_budget_progress(now_ms()).unwrap_or_default();
                let categories = self.core.list_categories().unwrap_or_default();
                let rows: Vec<serde_json::Value> = budgets
                    .iter()
                    .filter(|b| b.is_active && b.period == BudgetPeriod::Monthly)
                    .map(|budget| {
                        let item = progress.iter().find(|p| p.budget_id == budget.id);
                        let category = categories
                            .iter()
                            .find(|c| c.id == budget.category_id)
                            .map(|c| c.name.clone())
                            .unwrap_or_else(|| budget.name.clone());
                        serde_json::json!({
                            "budgetId": budget.id,
                            "categoryId": budget.category_id,
                            "category": category,
                            "period": "monthly",
                            "amount": budget.amount,
                            "spent": item.map(|i| i.spent).unwrap_or(0.0),
                            "remaining": item.map(|i| i.remaining).unwrap_or(budget.amount),
                            "percentage": item.map(|i| i.percentage).unwrap_or(0.0),
                        })
                    })
                    .collect();
                serde_json::json!({
                    "month": arg_str("month").unwrap_or_else(|| format_date(start)[..7].to_string()),
                    "budgets": rows,
                })
            }
            "get_spending_by_category" => {
                let (start, end) = self.ai_range(&args);
                let transactions = self
                    .core
                    .filter_transactions(&TransactionFilter {
                        start_date: Some(start),
                        end_date: Some(end),
                        ..Default::default()
                    })
                    .unwrap_or_default();
                let categories = self.core.list_categories().unwrap_or_default();
                let mut income = 0.0;
                let mut expenses = 0.0;
                let mut by_category = std::collections::BTreeMap::<String, f64>::new();
                for tx in transactions {
                    match tx.tx_type {
                        TxType::Income => income += tx.amount,
                        TxType::Expense => {
                            expenses += tx.amount;
                            *by_category
                                .entry(tx.category.unwrap_or_else(|| "uncategorized".to_string()))
                                .or_default() += tx.amount;
                        }
                        _ => {}
                    }
                }
                let rows: Vec<serde_json::Value> = by_category
                    .into_iter()
                    .map(|(id, amount)| {
                        let name = categories
                            .iter()
                            .find(|c| c.id == id)
                            .map(|c| c.name.clone())
                            .unwrap_or_else(|| id.clone());
                        serde_json::json!({"category": id, "name": name, "amount": amount})
                    })
                    .collect();
                serde_json::json!({
                    "from": start,
                    "to": end,
                    "income": income,
                    "expenses": expenses,
                    "net": income - expenses,
                    "byCategory": rows,
                })
            }
            "get_zap_summary" => {
                let (start, end) = self.ai_range(&args);
                let transactions = self
                    .core
                    .filter_transactions(&TransactionFilter {
                        start_date: Some(start),
                        end_date: Some(end),
                        ..Default::default()
                    })
                    .unwrap_or_default();
                let mut received = 0.0;
                let mut sent = 0.0;
                let mut count = 0;
                for tx in transactions {
                    if tx.bolt11.as_deref().unwrap_or_default().is_empty() {
                        continue;
                    }
                    count += 1;
                    if tx.tx_type == TxType::Income {
                        received += tx.amount;
                    } else {
                        sent += tx.amount;
                    }
                }
                serde_json::json!({
                    "from": start,
                    "to": end,
                    "receivedSats": received,
                    "sentSats": sent,
                    "netSats": received - sent,
                    "count": count,
                })
            }
            "search_journal_notes" => {
                let query = arg_str("query").unwrap_or_default();
                if query.trim().is_empty() {
                    return serde_json::json!({"query": query, "notes": []});
                }
                let limit = args
                    .get("limit")
                    .and_then(|v| v.as_i64())
                    .unwrap_or(5)
                    .clamp(1, 50) as usize;
                let entries = self
                    .core
                    .filter_journal(&JournalFilter {
                        search: Some(query.clone()),
                        limit: Some(limit),
                        ..Default::default()
                    })
                    .unwrap_or_default();
                let notes: Vec<serde_json::Value> = entries
                    .into_iter()
                    .map(|entry| {
                        serde_json::json!({
                            "id": entry.id,
                            "title": if entry.title.is_empty() { ai_snippet(&entry.text, 60) } else { entry.title },
                            "snippet": ai_snippet(&entry.text, 140),
                            "createdAt": entry.created_at,
                        })
                    })
                    .collect();
                serde_json::json!({"query": query, "notes": notes})
            }
            "propose_transaction" => {
                let amount = args
                    .get("amount")
                    .and_then(|v| v.as_str().map(str::to_string).or_else(|| Some(v.to_string())))
                    .unwrap_or_default();
                let parsed = amount.parse::<f64>().unwrap_or(0.0);
                if parsed <= 0.0 {
                    return serde_json::json!({"error": "amount must be a positive number"});
                }
                let currency = arg_str("currency")
                    .unwrap_or_else(|| "SAT".to_string())
                    .to_uppercase();
                let currency = if currency == "SATS" { "SAT".to_string() } else { currency };
                if !["SAT", "LAK", "THB", "USD"].contains(&currency.as_str()) {
                    return serde_json::json!({"error": format!("Unsupported currency: {currency}")});
                }
                serde_json::json!({
                    "type": "proposal",
                    "requiresConfirmation": true,
                    "draft": {
                        "amount": amount,
                        "currency": currency,
                        "category": arg_str("category").unwrap_or_default(),
                        "note": arg_str("note").unwrap_or_default(),
                        "occurredAt": arg_str("occurredAt").unwrap_or_default(),
                    }
                })
            }
            _ => serde_json::json!({"error": format!("Unknown tool: {name}")}),
        }
    }

    fn ai_range(&self, args: &serde_json::Value) -> (i64, i64) {
        let fallback = month_bounds(now_ms());
        let start = args
            .get("from")
            .and_then(|v| v.as_str())
            .and_then(parse_date_ms)
            .unwrap_or(fallback.0);
        let end = args
            .get("to")
            .and_then(|v| v.as_str())
            .and_then(parse_date_ms)
            .map(|value| value + MS_PER_DAY - 1)
            .unwrap_or(fallback.1);
        if start <= end {
            (start, end)
        } else {
            (end, start)
        }
    }

    fn save_ai_draft(&mut self, index: usize) {
        let Some(draft) = self.ai_messages.get(index).and_then(|m| m.draft.clone()) else {
            return;
        };
        let amount = draft.amount.parse::<f64>().unwrap_or(0.0);
        if amount <= 0.0 {
            self.error = "Amount must be a positive number".to_string();
            return;
        }
        let tx = Transaction {
            id: self.next_id("tx"),
            owner: String::new(),
            tx_type: TxType::Expense,
            amount,
            unit: CurrencyCode::parse(&draft.currency),
            fiat_amount: None,
            fiat_currency: None,
            sats_amount: None,
            description: draft.note.clone(),
            category: draft.category.clone(),
            direction: None,
            account_id: None,
            from_account_id: None,
            to_account_id: None,
            target_amount: None,
            asset_id: None,
            asset_quantity: None,
            tags: Vec::new(),
            attachment_url: None,
            sender: None,
            sender_pubkey: None,
            recipient: None,
            bolt11: None,
            preimage: None,
            event_id: None,
            relay: None,
            is_manual: true,
            created_at: now_ms(),
            updated_at: 0,
        };
        match self.core.upsert_transaction(tx, now_ms()) {
            Ok(_) => {
                if let Some(message) = self.ai_messages.get_mut(index) {
                    message.saved = true;
                }
                self.set_ok("Transaction saved from assistant draft");
                self.refresh_transactions();
                self.refresh_dashboard();
                self.refresh_sync();
                self.schedule_auto_flush();
            }
            Err(error) => self.error = error.to_string(),
        }
    }

    fn load_api_keys(&mut self) {
        if !self.ai_authenticated() {
            return;
        }
        match self.ai_client.list_api_keys(&self.core) {
            Ok(list) => {
                self.api_keys = list.keys;
                self.api_key_apps = list.available_apps;
                if self.new_api_key_app.is_empty()
                    || !self
                        .api_key_apps
                        .iter()
                        .any(|app| app.id == self.new_api_key_app)
                {
                    self.new_api_key_app = self
                        .api_key_apps
                        .first()
                        .map(|app| app.id.clone())
                        .unwrap_or_else(|| "cli".to_string());
                }
                self.api_key_error = None;
                self.api_keys_loaded = true;
            }
            Err(error) => {
                self.api_key_error = Some(error);
                self.api_keys_loaded = true;
            }
        }
    }

    fn create_api_key(&mut self) {
        let name = self.new_api_key_name.trim().to_string();
        if name.is_empty() {
            self.api_key_error = Some("Give the key a name.".to_string());
            return;
        }
        let expires = if self.new_api_key_expiry_days == 0 {
            None
        } else {
            Some(self.new_api_key_expiry_days)
        };
        let app_id = self.new_api_key_app.clone();
        match self
            .ai_client
            .create_api_key(&self.core, &name, &app_id, expires)
        {
            Ok(created) => {
                self.created_api_key = Some(created);
                self.created_api_key_revealed = false;
                self.new_api_key_name.clear();
                self.api_key_error = None;
                self.set_ok("API key created");
                self.load_api_keys();
            }
            Err(error) => self.api_key_error = Some(error),
        }
    }

    fn revoke_api_key(&mut self, id: String) {
        match self.ai_client.revoke_api_key(&self.core, &id) {
            Ok(()) => {
                self.pending_revoke_api_key = None;
                self.api_key_error = None;
                self.set_ok("API key revoked");
                self.load_api_keys();
            }
            Err(error) => self.api_key_error = Some(error),
        }
    }

    fn refresh_ai_balance(&mut self) {
        let Some(access) = self.ai_access() else {
            return;
        };
        match self.ai_client.balance(&access) {
            Ok(balance) => {
                self.ai_balance = Some(balance);
                self.ai_error = None;            }
            Err(error) => self.ai_error = Some(error),
        }
    }

    fn cancel_ai_topup_polling(&mut self) {
        self.ai_topup_cancel.store(true, Ordering::Relaxed);
        self.ai_topup_rx = None;
    }

    fn open_ai_topup(&mut self) {
        let Some(access) = self.ai_access() else {
            return;
        };
        self.cancel_ai_topup_polling();
        self.ai_show_topup = true;
        self.ai_topup_order_id = None;
        self.ai_invoice = None;
        self.ai_topup_status = None;
        self.ai_topup_pack = None;
        self.ai_invoice_copied_until = None;
        self.ai_error = None;
        self.ai_gift_notice = None;
        match self.ai_client.packs(&access) {
            Ok(packs) => self.ai_packs = packs,
            Err(error) => self.ai_error = Some(error),
        }
        // Gifts are additive; never block top-ups when the endpoint is absent.
        self.ai_gifts = self.ai_client.gifts(&access).unwrap_or_default();
        if let Ok(balance) = self.ai_client.balance(&access) {
            self.ai_balance = Some(balance);
        }
    }

    fn claim_ai_gift(&mut self, gift_id: String) {
        let Some(access) = self.ai_access() else {
            return;
        };
        if self.ai_claiming_gift.is_some() {
            return;
        }
        self.ai_claiming_gift = Some(gift_id.clone());
        self.ai_gift_notice = None;
        self.ai_error = None;
        match self.ai_client.claim_gift(&access, &gift_id) {
            Ok((balance, applied)) => {
                self.ai_balance = Some(balance);
                self.ai_gifts.retain(|gift| {
                    gift.get("id").and_then(|value| value.as_str()) != Some(gift_id.as_str())
                });
                self.ai_gift_notice = Some(if applied {
                    "Gift claimed — credits added.".to_string()
                } else {
                    "Gift already claimed.".to_string()
                });
            }
            Err(error) => self.ai_error = Some(error),
        }
        self.ai_claiming_gift = None;
    }

    fn start_ai_topup(&mut self, pack_id: String, pack_meta: (String, String, String)) {
        let Some(access) = self.ai_access() else {
            return;
        };
        self.cancel_ai_topup_polling();
        match self.ai_client.create_topup(&access, &pack_id) {
            Ok((order, invoice)) => {
                self.ai_topup_order_id = Some(order.clone());
                self.ai_topup_pack = Some(pack_meta);
                self.ai_invoice = Some(invoice);
                self.ai_invoice_copied_until = None;
                self.ai_topup_status = Some("Waiting for payment…".to_string());
                self.ai_error = None;
                let (sender, receiver) = mpsc::channel();
                self.ai_topup_rx = Some(receiver);
                let client = self.ai_client.clone();
                let cancel = Arc::new(AtomicBool::new(false));
                self.ai_topup_cancel = cancel.clone();
                std::thread::spawn(move || {
                    match client.wait_for_payment(&access, &order, &cancel) {
                        Ok(status) => {
                            let _ = sender.send(AiEvent::TopupStatus(status.clone()));
                            if status == "paid" {
                                if let Ok(balance) = client.balance(&access) {
                                    let _ = sender.send(AiEvent::Balance(balance));
                                }
                            }
                        }
                        Err(error) => {
                            let _ = sender.send(AiEvent::TopupStatus(error));
                        }
                    }
                });
            }
            Err(error) => {
                self.ai_error = Some(error);
                self.ai_show_topup = true;
            }
        }
    }

    fn recheck_ai_topup(&mut self) {
        let Some(order_id) = self.ai_topup_order_id.clone() else {
            return;
        };
        let Some(access) = self.ai_access() else {
            return;
        };
        match self.ai_client.order_status(&access, &order_id) {
            Ok(status) => match status.as_str() {
                "paid" => {
                    self.cancel_ai_topup_polling();
                    self.ai_topup_status = Some("Paid — credits added".to_string());
                    if let Ok(balance) = self.ai_client.balance(&access) {
                        self.ai_balance = Some(balance);
                    }
                }
                "expired" => {
                    self.cancel_ai_topup_polling();
                    self.ai_topup_status = Some("Invoice expired".to_string());
                }
                "failed" => {
                    self.cancel_ai_topup_polling();
                    self.ai_topup_status = Some("Payment failed".to_string());
                }
                _ => {
                    self.ai_topup_status = Some("Waiting for payment…".to_string());
                    if let Ok(balance) = self.ai_client.balance(&access) {
                        self.ai_balance = Some(balance);
                    }
                }
            },
            Err(error) => {
                self.ai_topup_status = Some(error);
            }
        }
    }

    fn ai_topup_window(&mut self, ctx: &egui::Context) {
        if !self.ai_show_topup {
            return;
        }
        let packs = self.ai_packs.clone();
        let gifts = self.ai_gifts.clone();
        let claiming_gift = self.ai_claiming_gift.clone();
        let gift_notice = self.ai_gift_notice.clone();
        let mut claim_gift: Option<String> = None;
        let mut buy: Option<(String, (String, String, String))> = None;
        let mut retry_packs = false;
        let mut recheck_now = false;
        let mut back_to_packs = false;
        let mut close = false;
        let mut copied_now = false;
        let showing_invoice = self.ai_invoice.is_some();
        let title = if showing_invoice {
            "Pay with Lightning"
        } else {
            "Top up AI credits"
        };

        egui::Window::new(title)
            .collapsible(false)
            .resizable(false)
            .default_width(360.0)
            .max_height(560.0)
            .show(ctx, |ui| {
                egui::ScrollArea::vertical().show(ui, |ui| {
                    if let Some(balance) = &self.ai_balance {
                        ui.label(
                            RichText::new(format!(
                                "Balance: {} credits",
                                format_credit_str(balance)
                            ))
                            .size(12.0)
                            .strong()
                            .color(pz().text),
                        );
                    }

                    if let Some(invoice) = &self.ai_invoice {
                        if let Some((label, credits, sats)) = &self.ai_topup_pack {
                            ui.add_space(4.0);
                            egui::Frame::NONE
                                .fill(pz().surface2)
                                .corner_radius(egui::CornerRadius::same(10))
                                .inner_margin(egui::Margin::symmetric(10, 8))
                                .show(ui, |ui| {
                                    ui.horizontal(|ui| {
                                        ui.vertical(|ui| {
                                            ui.label(RichText::new(label).strong().color(pz().text));
                                            ui.label(
                                                RichText::new(format!(
                                                    "{} credits",
                                                    format_credit_str(credits)
                                                ))
                                                .size(10.5)
                                                .color(pz().muted),
                                            );
                                        });
                                        ui.with_layout(
                                            egui::Layout::right_to_left(egui::Align::Center),
                                            |ui| {
                                                ui.label(
                                                    RichText::new(format!(
                                                        "{} sats",
                                                        format_credit_str(sats)
                                                    ))
                                                    .strong()
                                                    .color(pz().zap),
                                                );
                                            },
                                        );
                                    });
                                });
                        }

                        ui.add_space(8.0);
                        ui.vertical_centered(|ui| {
                            draw_qr_code(ui, &invoice.to_uppercase(), 196.0);
                        });
                        ui.add_space(6.0);

                        if let Some(status) = &self.ai_topup_status {
                            let status_color = if status.starts_with("Paid") {
                                pz().income
                            } else if status.contains("expired") || status.contains("failed") {
                                pz().expense
                            } else {
                                pz().zap
                            };
                            ui.vertical_centered(|ui| {
                                ui.label(
                                    RichText::new(status)
                                        .size(11.5)
                                        .strong()
                                        .color(status_color),
                                );
                            });
                        }

                        ui.add_space(4.0);
                        let short_inv = if invoice.len() > 38 {
                            format!("{}…{}", &invoice[..20], &invoice[invoice.len() - 12..])
                        } else {
                            invoice.clone()
                        };
                        let is_copied = self
                            .ai_invoice_copied_until
                            .map(|until| Instant::now() < until)
                            .unwrap_or(false);
                        ui.horizontal(|ui| {
                            ui.label(
                                RichText::new(&short_inv)
                                    .size(10.0)
                                    .monospace()
                                    .color(pz().text2),
                            );
                            ui.with_layout(
                                egui::Layout::right_to_left(egui::Align::Center),
                                |ui| {
                                    let copy_label = if is_copied { "Copied" } else { "Copy" };
                                    if ui.button(copy_label).clicked() {
                                        ctx.copy_text(invoice.clone());
                                        copied_now = true;
                                    }
                                },
                            );
                        });

                        ui.add_space(6.0);
                        let is_paid = self
                            .ai_topup_status
                            .as_deref()
                            .map(|s| s.starts_with("Paid"))
                            .unwrap_or(false);
                        if is_paid {
                            if ui.button("Done").clicked() {
                                close = true;
                            }
                        } else {
                            ui.horizontal_wrapped(|ui| {
                                if ui.button("Open Lightning wallet").clicked() {
                                    ctx.open_url(egui::OpenUrl::new_tab(format!(
                                        "lightning:{invoice}"
                                    )));
                                }
                                if ui.button("Check payment").clicked() {
                                    recheck_now = true;
                                }
                                if ui.button("Choose another pack").clicked() {
                                    back_to_packs = true;
                                }
                                if ui.button("Close").clicked() {
                                    close = true;
                                }
                            });
                            ui.add_space(4.0);
                            ui.label(
                                RichText::new("Invoices expire after about 15 minutes.")
                                    .size(10.0)
                                    .color(pz().muted),
                            );
                        }
                    } else {
                        if !gifts.is_empty() {
                            ui.label(
                                RichText::new("Gifts for you")
                                    .size(10.0)
                                    .strong()
                                    .color(pz().muted),
                            );
                            ui.add_space(3.0);
                            for gift in &gifts {
                                let id = gift
                                    .get("id")
                                    .and_then(|v| v.as_str())
                                    .unwrap_or_default()
                                    .to_string();
                                let title = gift
                                    .get("title")
                                    .and_then(|v| v.as_str())
                                    .unwrap_or("Gift")
                                    .to_string();
                                let amount = gift
                                    .get("amountUnits")
                                    .map(|v| v.as_str().unwrap_or(&v.to_string()).to_string())
                                    .unwrap_or_default();
                                let claiming = claiming_gift.as_deref() == Some(id.as_str());
                                egui::Frame::NONE
                                    .fill(pz().zap.gamma_multiply(0.12))
                                    .corner_radius(egui::CornerRadius::same(10))
                                    .inner_margin(egui::Margin::symmetric(10, 8))
                                    .show(ui, |ui| {
                                        ui.horizontal(|ui| {
                                            ui.vertical(|ui| {
                                                ui.label(
                                                    RichText::new(&title)
                                                        .strong()
                                                        .color(pz().text),
                                                );
                                                if let Some(message) =
                                                    gift.get("message").and_then(|value| value.as_str())
                                                {
                                                    ui.label(
                                                        RichText::new(message)
                                                            .size(10.0)
                                                            .color(pz().muted),
                                                    );
                                                }
                                                ui.label(
                                                    RichText::new(format!(
                                                        "+{} credits",
                                                        format_credit_str(&amount)
                                                    ))
                                                    .size(10.5)
                                                    .strong()
                                                    .color(pz().zap),
                                                );
                                            });
                                            ui.with_layout(
                                                egui::Layout::right_to_left(
                                                    egui::Align::Center,
                                                ),
                                                |ui| {
                                                    let label = if claiming {
                                                        "Claiming…"
                                                    } else {
                                                        "Claim"
                                                    };
                                                    if ui
                                                        .add_enabled(
                                                            claiming_gift.is_none(),
                                                            egui::Button::new(label),
                                                        )
                                                        .clicked()
                                                    {
                                                        claim_gift = Some(id.clone());
                                                    }
                                                },
                                            );
                                        });
                                    });
                                ui.add_space(4.0);
                            }
                            if let Some(notice) = &gift_notice {
                                ui.label(
                                    RichText::new(notice).size(10.5).color(pz().zap),
                                );
                            }
                            ui.add_space(4.0);
                        }
                        ui.label(
                            RichText::new(
                                "Choose a pack. Credits are added automatically after the Lightning invoice is paid.",
                            )
                            .size(10.5)
                            .color(pz().muted),
                        );
                        ui.add_space(6.0);
                        if let Some(error) = &self.ai_error {
                            ui.label(RichText::new(error).size(10.5).color(pz().expense));
                            ui.add_space(4.0);
                        }
                        if packs.is_empty() {
                            ui.label(
                                RichText::new("No credit packs available.")
                                    .size(11.0)
                                    .color(pz().muted),
                            );
                            if ui.button("Retry").clicked() {
                                retry_packs = true;
                            }
                        } else {
                            for pack in &packs {
                                let id = pack
                                    .get("id")
                                    .and_then(|v| v.as_str())
                                    .unwrap_or_default()
                                    .to_string();
                                let label = pack
                                    .get("label")
                                    .and_then(|v| v.as_str())
                                    .unwrap_or("Credit pack")
                                    .to_string();
                                let credits = pack
                                    .get("credits")
                                    .map(|v| v.as_str().unwrap_or(&v.to_string()).to_string())
                                    .unwrap_or_default();
                                let sats = pack
                                    .get("prices")
                                    .and_then(|p| p.get("SAT"))
                                    .map(|v| v.as_str().unwrap_or(&v.to_string()).to_string())
                                    .unwrap_or_default();
                                let btn_text = format!(
                                    "{label}  ·  {} credits  ·  {} sats",
                                    format_credit_str(&credits),
                                    format_credit_str(&sats),
                                );
                                if ui
                                    .add_sized(
                                        [ui.available_width(), 36.0],
                                        egui::Button::new(btn_text),
                                    )
                                    .clicked()
                                {
                                    buy = Some((id, (label, credits, sats)));
                                }
                                ui.add_space(4.0);
                            }
                        }
                        ui.add_space(6.0);
                        ui.horizontal(|ui| {
                            ui.label(
                                RichText::new("Zero-retention · pay with any Lightning wallet")
                                    .size(10.0)
                                    .color(pz().muted),
                            );
                            ui.with_layout(
                                egui::Layout::right_to_left(egui::Align::Center),
                                |ui| {
                                    if ui.button("Close").clicked() {
                                        close = true;
                                    }
                                },
                            );
                        });
                    }
                });
            });

        if copied_now {
            self.ai_invoice_copied_until = Some(Instant::now() + std::time::Duration::from_secs(2));
        }
        if let Some(id) = claim_gift {
            self.claim_ai_gift(id);
        }
        if retry_packs {
            self.open_ai_topup();
        }
        if let Some((id, meta)) = buy {
            self.start_ai_topup(id, meta);
        }
        if recheck_now {
            self.recheck_ai_topup();
        }
        if back_to_packs {
            self.cancel_ai_topup_polling();
            self.ai_topup_order_id = None;
            self.ai_invoice = None;
            self.ai_topup_pack = None;
            self.ai_topup_status = None;
            self.ai_invoice_copied_until = None;
        }
        if close {
            self.cancel_ai_topup_polling();
            self.ai_show_topup = false;
        }
    }

    // -- UI: Settings ------------------------------------------------------

    fn tab_settings(&mut self, ui: &mut egui::Ui) {
        let lang = self.appearance.lang;
        ui.heading(i18n::t(lang, "profile.title"));
        ui.separator();

        pz_card_frame().show(ui, |ui| {
            pz_section(
                ui,
                "AI assistant",
                "Credits & privacy",
                Some("Zero-retention by default; only tool aggregates leave the device"),
            );
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new(
                        self.ai_balance
                            .as_ref()
                            .map(|b| format!("{b} credits"))
                            .unwrap_or_else(|| {
                                if self.ai_connected {
                                    "Tap Top up to load balance".to_string()
                                } else {
                                    "Open the Assistant tab to connect".to_string()
                                }
                            }),
                    )
                    .size(12.0)
                    .color(pz().text2),
                );
                if ui.button("Top up").clicked() {
                    self.open_ai_topup();
                }
                if ui.button("Refresh balance").clicked() {
                    self.refresh_ai_balance();
                }
            });
        });
        ui.add_space(8.0);

        let mut refresh_api_keys = false;
        let mut create_api_key = false;
        let mut revoke_api_key: Option<String> = None;
        let mut cancel_revoke = false;
        let api_keys = self.api_keys.clone();
        let api_key_apps = self.api_key_apps.clone();
        let created_api_key = self.created_api_key.clone();
        let pending_revoke = self.pending_revoke_api_key.clone();
        pz_card_frame().show(ui, |ui| {
            pz_section(
                ui,
                "Developer",
                "API keys",
                Some("Personal keys for ZCode, Pi and other OpenAI-compatible CLIs"),
            );
            ui.horizontal(|ui| {
                ui.label(RichText::new("Base URL").size(11.0).color(pz().muted));
                ui.monospace(self.ai_client.api_key_base_url());
                if ui.small_button("Copy").clicked() {
                    ui.ctx().copy_text(self.ai_client.api_key_base_url());
                    self.set_ok("Base URL copied");
                }
            });
            ui.label(
                RichText::new("Keys only work with AI endpoints and cannot manage apps, keys, or billing.")
                    .size(10.0)
                    .color(pz().muted),
            );

            if !self.ai_authenticated() {
                ui.label(
                    RichText::new("Connect a Nostr identity to manage API keys.")
                        .size(11.0)
                        .color(pz().muted),
                );
            } else {
                if !self.api_keys_loaded {
                    refresh_api_keys = true;
                }
                if let Some(error) = &self.api_key_error {
                    ui.label(RichText::new(error).size(11.0).color(pz().expense));
                }
                if ui.button("Refresh keys").clicked() {
                    refresh_api_keys = true;
                }

                ui.add_space(4.0);
                if api_keys.is_empty() {
                    ui.label(
                        RichText::new("No API keys yet. Create one for your CLI below.")
                            .size(12.0)
                            .color(pz().text2),
                    );
                } else {
                    for key in &api_keys {
                        let last_used = key
                            .last_used_at
                            .as_deref()
                            .map(api_date_label)
                            .unwrap_or_else(|| "never used".to_string());
                        let expiry = key
                            .expires_at
                            .as_deref()
                            .map(|value| format!("expires {}", api_date_label(value)))
                            .unwrap_or_else(|| "no expiry".to_string());
                        ui.horizontal(|ui| {
                            ui.vertical(|ui| {
                                ui.label(
                                    RichText::new(&key.name)
                                        .size(13.0)
                                        .strong()
                                        .color(pz().text),
                                );
                                ui.label(
                                    RichText::new(format!(
                                        "{} ({}) · {}…",
                                        key.app_name, key.app_id, key.prefix
                                    ))
                                    .size(11.0)
                                    .color(pz().muted),
                                );
                                ui.label(
                                    RichText::new(format!(
                                        "Created {} · {} · {}",
                                        api_date_label(&key.created_at),
                                        last_used,
                                        expiry
                                    ))
                                    .size(10.0)
                                    .color(pz().muted),
                                );
                            });
                            if ui.small_button("Revoke").clicked() {
                                self.pending_revoke_api_key = Some(key.id.clone());
                            }
                        });
                        ui.separator();
                    }
                }

                if let Some(pending_id) = &pending_revoke {
                    if api_keys.iter().any(|key| &key.id == pending_id) {
                        ui.horizontal(|ui| {
                            ui.label(
                                RichText::new("Revoke this key? It stops working immediately.")
                                    .size(11.0)
                                    .color(pz().expense),
                            );
                            if ui.small_button("Confirm revoke").clicked() {
                                revoke_api_key = Some(pending_id.clone());
                            }
                            if ui.small_button("Cancel").clicked() {
                                cancel_revoke = true;
                            }
                        });
                    }
                }

                ui.add_space(4.0);
                ui.horizontal(|ui| {
                    ui.label(RichText::new("Name").size(11.0).color(pz().muted));
                    ui.add(
                        egui::TextEdit::singleline(&mut self.new_api_key_name)
                            .hint_text("zcode-laptop")
                            .desired_width(200.0),
                    );
                });
                ui.horizontal(|ui| {
                    ui.label(RichText::new("App").size(11.0).color(pz().muted));
                    for app in &api_key_apps {
                        if ui
                            .selectable_label(self.new_api_key_app == app.id, &app.name)
                            .clicked()
                        {
                            self.new_api_key_app = app.id.clone();
                        }
                    }
                });
                ui.horizontal(|ui| {
                    ui.label(RichText::new("Expires").size(11.0).color(pz().muted));
                    for (days, label) in [(90u32, "90 days"), (30, "30 days"), (365, "1 year"), (0, "Never")] {
                        if ui
                            .selectable_label(self.new_api_key_expiry_days == days, label)
                            .clicked()
                        {
                            self.new_api_key_expiry_days = days;
                        }
                    }
                });
                if ui.button("Create key").clicked() {
                    create_api_key = true;
                }
            }

            if let Some(created) = &created_api_key {
                ui.add_space(6.0);
                ui.label(
                    RichText::new(format!("{} · {}", created.name, created.app_name))
                        .size(11.0)
                        .color(pz().text2),
                );
                ui.label(
                    RichText::new("Copy this key now; it is shown only once.")
                        .size(11.0)
                        .color(pz().zap),
                );
                ui.horizontal(|ui| {
                    let shown = if self.created_api_key_revealed {
                        created.api_key.clone()
                    } else {
                        "••••••••••••••••".to_string()
                    };
                    ui.monospace(shown);
                    if ui
                        .small_button(if self.created_api_key_revealed {
                            "Hide"
                        } else {
                            "Reveal"
                        })
                        .clicked()
                    {
                        self.created_api_key_revealed = !self.created_api_key_revealed;
                    }
                    if ui.small_button("Copy").clicked() {
                        ui.ctx().copy_text(created.api_key.clone());
                        self.set_ok("API key copied");
                    }
                    if ui.small_button("Dismiss").clicked() {
                        self.created_api_key = None;
                        self.created_api_key_revealed = false;
                    }
                });
            }
        });
        if refresh_api_keys {
            self.load_api_keys();
        }
        if create_api_key {
            self.create_api_key();
        }
        if cancel_revoke {
            self.pending_revoke_api_key = None;
        }
        if let Some(id) = revoke_api_key {
            self.revoke_api_key(id);
        }
        ui.add_space(8.0);

        let mut appearance_changed = false;
        pz_card_frame().show(ui, |ui| {
            pz_section(
                ui,
                "Appearance",
                "Theme & style",
                Some("Same preferences as the web app"),
            );
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                ui.label(
                    RichText::new(i18n::t(lang, "profile.language"))
                        .size(11.0)
                        .color(pz().muted),
                );
                for option in i18n::PzLang::ALL {
                    let label = format!("{} {}", option.flag(), option.native_label());
                    if ui
                        .selectable_label(self.appearance.lang == option, label)
                        .clicked()
                        && self.appearance.lang != option
                    {
                        self.appearance.lang = option;
                        let _ = self.core.save_preferences(
                            Some(option.key().to_string()),
                            None,
                            now_ms(),
                        );
                        appearance_changed = true;
                    }
                }
            });
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("Theme").size(11.0).color(pz().muted));
                for mode in [PzMode::Dark, PzMode::Light] {
                    if ui
                        .selectable_label(self.appearance.mode == mode, mode.label())
                        .clicked()
                        && self.appearance.mode != mode
                    {
                        self.appearance.mode = mode;
                        appearance_changed = true;
                    }
                }
            });
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("Accent").size(11.0).color(pz().muted));
                for preset in &PZ_ACCENT_PRESETS {
                    let selected = self.appearance.accent_hex.eq_ignore_ascii_case(preset.hex);
                    let (rect, response) =
                        ui.allocate_exact_size(egui::vec2(24.0, 24.0), egui::Sense::click());
                    ui.painter()
                        .circle_filled(rect.center(), 9.0, parse_hex(preset.hex));
                    if selected {
                        ui.painter().circle_stroke(
                            rect.center(),
                            11.5,
                            egui::Stroke::new(2.0_f32, pz().text),
                        );
                    }
                    let response = response.on_hover_text(preset.name);
                    if response.clicked() {
                        self.appearance.accent_hex = preset.hex.to_string();
                        appearance_changed = true;
                    }
                }
            });
            ui.horizontal(|ui| {
                ui.label(RichText::new("Custom").size(11.0).color(pz().muted));
                ui.add(
                    egui::TextEdit::singleline(&mut self.accent_input)
                        .desired_width(90.0)
                        .hint_text("#RRGGBB"),
                );
                if ui.button("Apply").clicked() {
                    if let Some(hex) = normalize_hex(&self.accent_input) {
                        self.appearance.accent_hex = hex;
                        appearance_changed = true;
                    }
                }
                ui.label(
                    RichText::new(&self.appearance.accent_hex)
                        .size(10.5)
                        .color(pz().accent),
                );
            });
            ui.add_space(4.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("Font").size(11.0).color(pz().muted));
                for font in [PzFont::System, PzFont::Mono, PzFont::Playful] {
                    if ui
                        .selectable_label(self.appearance.font == font, font.label())
                        .clicked()
                        && self.appearance.font != font
                    {
                        self.appearance.font = font;
                        appearance_changed = true;
                    }
                }
            });
            ui.add_space(4.0);
            if ui
                .checkbox(&mut self.appearance.compact, "Compact mode")
                .changed()
            {
                appearance_changed = true;
            }
        });
        if appearance_changed {
            self.apply_appearance(ui.ctx());
        }

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Identity");
            ui.label(format!("Owner: {}", self.info_str("owner")));
            if self.info_bool("authenticated") {
                ui.label(format!("npub: {}", self.info_str("npub")));
                ui.label(format!("pubkey: {}", self.info_str("pubkey")));
            } else {
                ui.label("Not authenticated (guest mode)");
            }
            ui.horizontal(|ui| {
                ui.label("nsec / hex secret:");
                ui.add(
                    egui::TextEdit::singleline(&mut self.import_secret)
                        .password(true)
                        .desired_width(320.0),
                );
                ui.checkbox(&mut self.import_claim_guest, "Claim guest records");
                if ui.button("Import").clicked() {
                    let secret = self.import_secret.trim().to_string();
                    if secret.is_empty() {
                        self.error = "Paste an nsec or 64-char hex secret key".to_string();
                    } else {
                        let result =
                            self.core
                                .import_account(&secret, self.import_claim_guest, now_ms());
                        match result {
                            Ok(info) => {
                                self.import_secret.clear();
                                self.set_ok(format!("Imported account {}", info.npub));
                                self.refresh_all();
                                self.trigger_auth_sync();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
            ui.horizontal(|ui| {
                if ui.button("Generate account").clicked() {
                    let result = self.core.generate_account(now_ms());
                    match result {
                        Ok(info) => {
                            self.generated_nsec = info.nsec.clone();
                            self.generated_nsec_revealed = false;
                            self.set_ok(format!(
                                "Generated {}. Store the nsec below now.",
                                info.npub
                            ));
                            self.refresh_all();
                            self.trigger_auth_sync();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Log out").clicked() {
                    self.cancel_auto_sync();
                    let result = self.core.logout(now_ms());
                    match result {
                        Ok(()) => {
                            self.ai_client.logout();
                            self.ai_messages.clear();
                            self.ai_history.clear();
                            self.ai_balance = None;
                            self.ai_connected = false;
                            self.generated_nsec = None;
                            self.generated_nsec_revealed = false;
                            self.set_ok("Logged out; guest mode restored");
                            self.refresh_all();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
            if let Some(nsec) = self.generated_nsec.clone() {
                ui.colored_label(
                    Color32::from_rgb(255, 193, 7),
                    "Store this nsec in your OS secret vault. It will not be shown again.",
                );
                ui.monospace(if self.generated_nsec_revealed {
                    nsec.clone()
                } else {
                    "••••••••••••••••••••••••".to_string()
                });
                ui.horizontal(|ui| {
                    if ui
                        .button(if self.generated_nsec_revealed {
                            "Hide"
                        } else {
                            "Reveal"
                        })
                        .clicked()
                    {
                        self.generated_nsec_revealed = !self.generated_nsec_revealed;
                    }
                    if ui.button("Copy nsec").clicked() {
                        ui.ctx().copy_text(nsec.clone());
                        self.set_ok("nsec copied to clipboard");
                    }
                    if ui.button("Forget nsec").clicked() {
                        self.generated_nsec = None;
                        self.generated_nsec_revealed = false;
                    }
                });
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Danger zone");
            ui.label(
                "Permanently delete every ledger account, transaction, journal entry, budget, \
                 recurring rule, category, cached rate, relay override, and the signing key.",
            );
            ui.label("This cannot be undone. Export an encrypted backup first if needed.");
            if ui
                .add(egui::Button::new(
                    RichText::new("Erase all data").color(Color32::from_rgb(229, 57, 53)),
                ))
                .clicked()
            {
                self.pending_erase = true;
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Relays");
            let relays = self.relays.clone();
            for url in relays {
                ui.horizontal(|ui| {
                    let status = self
                        .relay_statuses
                        .iter()
                        .find(|(candidate, _, _)| candidate == &url);
                    match status {
                        Some((_, true, _)) => {
                            ui.colored_label(Color32::from_rgb(76, 175, 80), "●");
                        }
                        Some((_, false, error)) => {
                            ui.colored_label(Color32::from_rgb(229, 57, 53), "●");
                            ui.label(error);
                        }
                        None => {
                            ui.label("○");
                        }
                    }
                    ui.monospace(&url);
                    if ui.small_button("Remove").clicked() {
                        let result = self.core.remove_relay(&url);
                        match result {
                            Ok(_) => {
                                self.set_ok("Relay removed");
                                self.refresh_relays();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                });
            }
            ui.horizontal(|ui| {
                ui.label("Add relay:");
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_relay)
                        .desired_width(320.0)
                        .hint_text("wss://relay.example.com"),
                );
                if ui.button("Add").clicked() {
                    let url = self.new_relay.trim().to_string();
                    if url.is_empty() {
                        self.error = "Relay URL is required".to_string();
                    } else {
                        let result = self.core.add_relay(&url);
                        match result {
                            Ok(_) => {
                                self.new_relay.clear();
                                self.set_ok("Relay added");
                                self.refresh_relays();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
                if ui.button("Probe relays").clicked() {
                    let result = self.core.probe_relays();
                    match result {
                        Ok(statuses) => {
                            self.relay_statuses = statuses
                                .into_iter()
                                .map(|status| (status.url, status.connected, status.error))
                                .collect();
                            self.set_ok("Relay probe complete");
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("BTC price");
            ui.horizontal(|ui| {
                ui.label("Currency:");
                ui.add(egui::TextEdit::singleline(&mut self.price_currency).desired_width(100.0));
                if ui.button("Refresh price").clicked() {
                    let currency = self.price_currency.trim().to_uppercase();
                    if currency.is_empty() {
                        self.error = "Currency code is required".to_string();
                    } else {
                        let result = self.core.refresh_price(&currency);
                        match result {
                            Ok(quote) => {
                                self.set_ok(format!(
                                    "BTC/{} = {:.2}",
                                    quote.currency, quote.btc_rate
                                ));
                                self.refresh_rates();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
            if self.rates.is_empty() {
                ui.label("No cached rates");
            } else {
                egui::Grid::new("rates_table")
                    .num_columns(4)
                    .striped(true)
                    .show(ui, |ui| {
                        ui.label(RichText::new("Currency").strong());
                        ui.label(RichText::new("BTC rate").strong());
                        ui.label(RichText::new("BTC/USD").strong());
                        ui.label(RichText::new("Updated").strong());
                        ui.end_row();
                        for rate in &self.rates {
                            ui.label(&rate.currency);
                            ui.monospace(format!("{:.2}", rate.btc_rate));
                            ui.monospace(format!("{:.2}", rate.btc_usd));
                            ui.label(format_ms(rate.updated_at_ms));
                            ui.end_row();
                        }
                    });
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Sync");
            if let Some(sync) = self.sync.clone() {
                ui.label(format!(
                    "{} · {} · pending {} · last synced {}",
                    if sync.online { "online" } else { "offline" },
                    if sync.authenticated {
                        "authenticated"
                    } else {
                        "guest"
                    },
                    sync.pending,
                    format_ms(sync.last_synced_at)
                ));
                if !sync.error.is_empty() {
                    ui.colored_label(Color32::from_rgb(229, 57, 53), &sync.error);
                }
            } else {
                ui.label("Status unavailable");
            }
            ui.horizontal_wrapped(|ui| {
                if ui.button("Flush outbox").clicked() {
                    let result = self.core.sync_flush(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Flush: published {}, failed {}, pending {} · {}",
                                report.published, report.failed, report.pending, report.error
                            );
                            self.refresh_sync();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Pull records").clicked() {
                    let result = self.core.sync_pull(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Pull: fetched {}, merged {} · {}",
                                report.fetched, report.merged, report.error
                            );
                            self.refresh_all();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Pull zaps").clicked() {
                    let result = self.core.sync_pull_zaps(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Zaps: fetched {}, merged {} · {}",
                                report.fetched, report.merged, report.error
                            );
                            self.refresh_transactions();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Retry now").clicked() {
                    let result = self.core.sync_retry_now(now_ms());
                    match result {
                        Ok(report) => {
                            self.sync_report = format!(
                                "Retry: published {}, failed {}, pending {} · {}",
                                report.published, report.failed, report.pending, report.error
                            );
                            self.refresh_sync();
                            self.refresh_dashboard();
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
            });
            if !self.sync_report.is_empty() {
                ui.label(&self.sync_report);
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Encrypted backup");
            ui.label("Export every owned record as a NIP-04 document encrypted to your Nostr key.");
            ui.horizontal(|ui| {
                if ui.button("Export backup").clicked() {
                    match self.core.export_backup(now_ms()) {
                        Ok(export) => {
                            let total: usize = export.counts.values().sum();
                            self.backup_text = export.ciphertext;
                            self.set_ok(format!("Exported {total} records"));
                        }
                        Err(error) => self.error = error.to_string(),
                    }
                }
                if ui.button("Clear export").clicked() {
                    self.backup_text.clear();
                }
            });
            if !self.backup_text.is_empty() {
                ui.add(
                    egui::TextEdit::multiline(&mut self.backup_text)
                        .desired_rows(4)
                        .desired_width(f32::INFINITY),
                );
            }
            ui.separator();
            ui.label("Paste a backup document to restore:");
            ui.add(
                egui::TextEdit::multiline(&mut self.restore_text)
                    .desired_rows(3)
                    .desired_width(f32::INFINITY),
            );
            if ui
                .add_enabled(
                    !self.restore_text.trim().is_empty(),
                    egui::Button::new("Restore backup"),
                )
                .clicked()
            {
                let payload = self.restore_text.trim().to_string();
                match self.core.import_backup(&payload, now_ms()) {
                    Ok(report) => {
                        self.restore_text.clear();
                        self.set_ok(format!("Restored {} records", report.imported));
                        self.refresh_all();
                        self.schedule_auto_flush();
                    }
                    Err(error) => self.error = error.to_string(),
                }
            }
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Categories");
            ui.label(
                "Built-in categories are read-only. Custom categories sync with your account.",
            );
            let categories = self.categories.clone();
            let mut delete: Option<String> = None;
            for category in &categories {
                ui.horizontal(|ui| {
                    ui.label(format!("{} {}", category.icon, category.name));
                    ui.label(format!("{:?}", category.category_type).to_lowercase());
                    if category.is_custom {
                        if ui.small_button("Delete").clicked() {
                            delete = Some(category.id.clone());
                        }
                    } else {
                        ui.label("built-in");
                    }
                });
            }
            if let Some(id) = delete {
                self.request_delete(DeleteKind::Category, id);
            }
            ui.horizontal(|ui| {
                ui.add(egui::TextEdit::singleline(&mut self.new_category_icon).desired_width(40.0));
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_category_name)
                        .desired_width(160.0)
                        .hint_text("Name"),
                );
                ui.add(
                    egui::TextEdit::singleline(&mut self.new_category_color).desired_width(90.0),
                );
                egui::ComboBox::from_id_salt("new_category_type")
                    .selected_text(&self.new_category_type)
                    .show_ui(ui, |ui| {
                        for option in ["expense", "income", "both"] {
                            ui.selectable_value(
                                &mut self.new_category_type,
                                option.to_string(),
                                option,
                            );
                        }
                    });
                if ui.button("Add category").clicked() {
                    let name = self.new_category_name.trim().to_string();
                    if name.is_empty() {
                        self.error = "Category name is required".to_string();
                    } else {
                        let at = now_ms();
                        let id = self.next_id("custom");
                        let icon = if self.new_category_icon.trim().is_empty() {
                            "🏷️".to_string()
                        } else {
                            self.new_category_icon.clone()
                        };
                        let color = if self.new_category_color.trim().is_empty() {
                            "#8C8C8C".to_string()
                        } else {
                            self.new_category_color.clone()
                        };
                        let category = Category {
                            id,
                            owner: String::new(),
                            name,
                            icon,
                            color,
                            category_type: parse_category_type(&self.new_category_type),
                            is_custom: true,
                            created_at: at,
                            updated_at: at,
                        };
                        match self.core.upsert_category(category, at) {
                            Ok(_) => {
                                self.new_category_name.clear();
                                self.set_ok("Category created");
                                self.refresh_categories();
                                self.schedule_auto_flush();
                            }
                            Err(error) => self.error = error.to_string(),
                        }
                    }
                }
            });
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Accounts");
            let accounts = self.accounts.clone();
            let mut edit: Option<LedgerAccount> = None;
            let mut delete: Option<String> = None;
            for account in &accounts {
                ui.horizontal(|ui| {
                    ui.label(format!(
                        "{} · {} · opening {:.2}{}",
                        account.name,
                        account.currency.code(),
                        account.opening_balance,
                        if account.is_default {
                            " · default"
                        } else {
                            ""
                        }
                    ));
                    if ui.small_button("Edit").clicked() {
                        edit = Some(account.clone());
                    }
                    if ui.small_button("Delete").clicked() {
                        delete = Some(account.id.clone());
                    }
                });
            }
            if accounts.is_empty() {
                ui.label("No accounts");
            }
            if let Some(account) = edit {
                self.edit_account(&account);
            }
            if let Some(id) = delete {
                self.request_delete(DeleteKind::Account, id);
            }
            self.account_form_ui(ui);
        });

        ui.add_space(8.0);
        ui.group(|ui| {
            ui.heading("Assets");
            let assets = self.assets.clone();
            let mut edit: Option<InvestmentAsset> = None;
            let mut delete: Option<String> = None;
            for asset in &assets {
                ui.horizontal(|ui| {
                    ui.label(format!(
                        "{} · {} · {}",
                        asset.name,
                        asset_subtype_label(asset.subtype),
                        asset.symbol
                    ));
                    if ui.small_button("Edit").clicked() {
                        edit = Some(asset.clone());
                    }
                    if ui.small_button("Delete").clicked() {
                        delete = Some(asset.id.clone());
                    }
                });
            }
            if assets.is_empty() {
                ui.label("No assets");
            }
            if let Some(asset) = edit {
                self.edit_asset(&asset);
            }
            if let Some(id) = delete {
                self.request_delete(DeleteKind::Asset, id);
            }
            self.asset_form_ui(ui);
        });
    }

    fn account_form_ui(&mut self, ui: &mut egui::Ui) {
        let editing = self.account_form.editing_id.is_some();
        ui.add_space(6.0);
        ui.label(if editing {
            "Edit account"
        } else {
            "Add account"
        });
        let form = &mut self.account_form;
        egui::Grid::new("account_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Currency");
                egui::ComboBox::from_id_salt("account_form_currency")
                    .selected_text(form.currency.clone())
                    .show_ui(ui, |ui| {
                        for currency in CURRENCIES {
                            ui.selectable_value(&mut form.currency, currency.to_string(), currency);
                        }
                    });
                ui.end_row();
                ui.label("Opening balance");
                ui.text_edit_singleline(&mut form.opening_balance);
                ui.end_row();
                ui.label("Default account");
                ui.checkbox(&mut form.is_default, "Use as primary");
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing {
                    "Save account"
                } else {
                    "Add account"
                })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.account_form = AccountForm::default();
        }
        if save {
            self.save_account_form();
        }
    }

    fn asset_form_ui(&mut self, ui: &mut egui::Ui) {
        let editing = self.asset_form.editing_id.is_some();
        ui.add_space(6.0);
        ui.label(if editing { "Edit asset" } else { "Add asset" });
        let form = &mut self.asset_form;
        egui::Grid::new("asset_form_grid")
            .num_columns(2)
            .spacing([8.0, 4.0])
            .show(ui, |ui| {
                ui.label("Name");
                ui.text_edit_singleline(&mut form.name);
                ui.end_row();
                ui.label("Subtype");
                egui::ComboBox::from_id_salt("asset_form_subtype")
                    .selected_text(asset_subtype_label(form.subtype))
                    .show_ui(ui, |ui| {
                        for subtype in ASSET_SUBTYPES {
                            ui.selectable_value(
                                &mut form.subtype,
                                subtype,
                                asset_subtype_label(subtype),
                            );
                        }
                    });
                ui.end_row();
                ui.label("Symbol");
                ui.text_edit_singleline(&mut form.symbol);
                ui.end_row();
            });
        let mut save = false;
        let mut cancel = false;
        ui.horizontal(|ui| {
            if ui
                .button(if editing { "Save asset" } else { "Add asset" })
                .clicked()
            {
                save = true;
            }
            if editing && ui.button("Cancel").clicked() {
                cancel = true;
            }
        });
        if cancel {
            self.asset_form = AssetForm::default();
        }
        if save {
            self.save_asset_form();
        }
    }

    fn splash_screen(&mut self, ctx: &egui::Context) {
        let body_tex = self.splash_body_texture.get_or_insert_with(|| {
            let image = egui::ColorImage::from_rgba_unmultiplied(
                [BRAND_ICON_SIZE, BRAND_ICON_SIZE],
                SPLASH_BODY_RGBA,
            );
            ctx.load_texture("pocketzap-splash-body", image, egui::TextureOptions::LINEAR)
        });
        let frame_tex = self.splash_frame_texture.get_or_insert_with(|| {
            let image = egui::ColorImage::from_rgba_unmultiplied(
                [BRAND_ICON_SIZE, BRAND_ICON_SIZE],
                SPLASH_FRAME_RGBA,
            );
            ctx.load_texture("pocketzap-splash-frame", image, egui::TextureOptions::LINEAR)
        });

        let elapsed = self.splash_started.elapsed().as_secs_f32();
        let t = (elapsed / 0.6).clamp(0.0, 1.0);
        let scale = if t >= 1.0 {
            1.0
        } else {
            1.0 - 0.6 * (-5.0 * t).exp() * (t * 8.0).cos()
        };
        let alpha = (elapsed / 0.5).clamp(0.0, 1.0);

        let with_alpha = |r: u8, g: u8, b: u8, a: f32| -> Color32 {
            Color32::from_rgba_unmultiplied(r, g, b, (a * 255.0).round() as u8)
        };

        let accent = pz().accent;
        let splash_top = Color32::from_rgb(0x0B, 0x09, 0x12);
        let splash_bottom = Color32::from_rgb(0x15, 0x10, 0x20);
        let title_color = with_alpha(255, 255, 255, alpha);
        let tertiary_color = with_alpha(0x9C, 0xA3, 0xAF, alpha);
        let quaternary_color = with_alpha(0x6B, 0x72, 0x80, alpha);
        let bolt_color = Color32::from_rgba_unmultiplied(
            accent.r(),
            accent.g(),
            accent.b(),
            (0.75 * alpha * 255.0).round() as u8,
        );

        egui::CentralPanel::default()
            .frame(egui::Frame::NONE.fill(splash_top))
            .show(ctx, |ui| {
                let rect = ui.max_rect();

                // Vertical dark gradient background
                let mut mesh = egui::Mesh::default();
                mesh.colored_vertex(rect.left_top(), splash_top);
                mesh.colored_vertex(rect.right_top(), splash_top);
                mesh.colored_vertex(rect.right_bottom(), splash_bottom);
                mesh.colored_vertex(rect.left_bottom(), splash_bottom);
                mesh.add_triangle(0, 1, 2);
                mesh.add_triangle(0, 2, 3);
                ui.painter().add(egui::Shape::mesh(mesh));

                let center_x = rect.center().x;
                let hero_center_y = rect.center().y - 28.0;
                let logo_size = 116.0 * scale;
                let logo_rect = egui::Rect::from_center_size(
                    egui::pos2(center_x, hero_center_y),
                    egui::vec2(logo_size, logo_size),
                );

                // Soft radial accent glow behind the pure vector bee
                for (radius, glow_a) in [(64.0_f32, 0.05_f32), (46.0, 0.10), (30.0, 0.16)] {
                    ui.painter().circle_filled(
                        egui::pos2(center_x, hero_center_y),
                        radius * scale,
                        Color32::from_rgba_unmultiplied(
                            accent.r(),
                            accent.g(),
                            accent.b(),
                            (glow_a * 255.0).round() as u8,
                        ),
                    );
                }

                // Dynamic-accent body + lightning stinger layer, then crisp outline/wing layer
                ui.put(
                    logo_rect,
                    egui::Image::new((body_tex.id(), egui::vec2(logo_size, logo_size)))
                        .tint(accent),
                );
                ui.put(
                    logo_rect,
                    egui::Image::new((frame_tex.id(), egui::vec2(logo_size, logo_size))),
                );

                // Title & subtitle below logo
                let text_top = hero_center_y + 48.0 + 24.0;
                let text_rect = egui::Rect::from_min_size(
                    egui::pos2(rect.left() + 24.0, text_top),
                    egui::vec2((rect.width() - 48.0).max(0.0), 80.0),
                );
                ui.scope_builder(egui::UiBuilder::new().max_rect(text_rect), |ui| {
                    ui.vertical_centered(|ui| {
                        ui.label(
                            RichText::new("PocketZap")
                                .size(24.0)
                                .strong()
                                .color(title_color),
                        );
                        ui.add_space(4.0);
                        ui.label(
                            RichText::new("Sovereign ledger & private journal")
                                .size(13.0)
                                .color(tertiary_color),
                        );
                    });
                });

                // Bottom footer: "from ⚡ BitOS · Nostr" + version
                let footer_rect = egui::Rect::from_min_size(
                    egui::pos2(rect.left() + 24.0, rect.bottom() - 78.0),
                    egui::vec2((rect.width() - 48.0).max(0.0), 54.0),
                );
                ui.scope_builder(egui::UiBuilder::new().max_rect(footer_rect), |ui| {
                    ui.vertical_centered(|ui| {
                        ui.horizontal(|ui| {
                            let row_w = 148.0;
                            let pad = ((ui.available_width() - row_w) * 0.5).max(0.0);
                            ui.add_space(pad);
                            ui.label(RichText::new("from").size(12.0).color(quaternary_color));
                            ui.label(RichText::new("⚡").size(13.0).color(bolt_color));
                            ui.label(
                                RichText::new("BitOS · Nostr")
                                    .size(13.0)
                                    .strong()
                                    .color(tertiary_color),
                            );
                        });
                        ui.add_space(6.0);
                        ui.label(
                            RichText::new(format!("v{}", env!("POCKETZAP_VERSION")))
                                .size(12.0)
                                .color(quaternary_color),
                        );
                    });
                });
            });
    }
}

impl eframe::App for DesktopApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        if !self.style_applied {
            configure_pz_style(ctx, &self.appearance);
            self.style_applied = true;
        }
        if self.show_splash {
            self.splash_screen(ctx);
            if self.splash_started.elapsed() >= SPLASH_DURATION {
                self.show_splash = false;
            }
            ctx.request_repaint_after(Duration::from_millis(16));
            return;
        }

        self.pump_ai_events(ctx);
        self.pump_dictation_events(ctx);
        self.pump_auto_sync(ctx);
        self.handle_shortcuts(ctx);
        self.top_bar(ctx);
        self.status_bar(ctx);
        self.side_bar(ctx);
        self.central(ctx);
        self.delete_modal(ctx);
        self.erase_modal(ctx);
        self.ai_topup_window(ctx);
    }
}

// ---------------------------------------------------------------------------
// Entry point
// ---------------------------------------------------------------------------

fn read_attachment(path: &Path) -> Result<AiAttachment, String> {
    let metadata = std::fs::metadata(path).map_err(|error| format!("Could not read image: {error}"))?;
    if metadata.len() > 8 * 1024 * 1024 {
        return Err("Image is too large (max 8 MB).".to_string());
    }
    let bytes = std::fs::read(path).map_err(|error| format!("Could not read image: {error}"))?;
    let extension = path
        .extension()
        .and_then(|value| value.to_str())
        .unwrap_or_default()
        .to_ascii_lowercase();
    let mime = match extension.as_str() {
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "webp" => "image/webp",
        "gif" => "image/gif",
        _ => "image/jpeg",
    };
    let name = path
        .file_name()
        .and_then(|value| value.to_str())
        .unwrap_or("Image")
        .to_string();
    let encoded = base64::engine::general_purpose::STANDARD.encode(bytes);
    Ok(AiAttachment {
        name,
        data_url: format!("data:{mime};base64,{encoded}"),
    })
}

fn default_appearance_path() -> Option<PathBuf> {
    default_db_path().and_then(|path| path.parent().map(|dir| dir.join("appearance.conf")))
}

fn default_db_path() -> Option<PathBuf> {
    if cfg!(target_os = "windows") {
        std::env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .map(|base| base.join("PocketZap").join("pocketzap.db"))
    } else {
        let base = std::env::var_os("XDG_DATA_HOME")
            .map(PathBuf::from)
            .or_else(|| {
                std::env::var_os("HOME")
                    .map(|home| PathBuf::from(home).join(".local").join("share"))
            });
        base.map(|path| path.join("pocketzap").join("pocketzap.db"))
    }
}

fn open_core() -> Result<(PocketZapCore, String), String> {
    if let Some(path) = default_db_path() {
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let db_path = path.to_string_lossy().to_string();
        let config = CoreConfig {
            db_path: Some(db_path),
            relay_urls: Vec::new(),
        };
        match PocketZapCore::try_new(config) {
            Ok(core) => return Ok((core, path.display().to_string())),
            Err(error) => {
                let config = CoreConfig::default();
                return match PocketZapCore::try_new(config) {
                    Ok(core) => Ok((core, format!("in-memory (SQLite open failed: {error})"))),
                    Err(fallback_error) => Err(format!(
                        "could not open SQLite ({error}) or in-memory fallback ({fallback_error})"
                    )),
                };
            }
        }
    }

    let config = CoreConfig::default();
    match PocketZapCore::try_new(config) {
        Ok(core) => Ok((core, "in-memory".to_string())),
        Err(error) => Err(format!("could not initialize in-memory core: {error}")),
    }
}

fn render_markdown_egui(ui: &mut egui::Ui, markdown: &str, streaming: bool) {
    let lines: Vec<&str> = markdown.lines().collect();
    let mut i = 0;
    let mut in_code = false;
    let mut code_buf = String::new();

    while i < lines.len() {
        let trimmed = lines[i].trim();
        if let Some(rest) = trimmed.strip_prefix("```") {
            let _ = rest;
            if in_code {
                in_code = false;
                egui::Frame::NONE
                    .fill(pz().surface)
                    .stroke(egui::Stroke::new(1.0_f32, pz().border_soft))
                    .corner_radius(egui::CornerRadius::same(8))
                    .inner_margin(egui::Margin::symmetric(10, 7))
                    .show(ui, |ui| {
                        ui.label(
                            RichText::new(code_buf.trim_end())
                                .size(11.0)
                                .monospace()
                                .color(pz().text),
                        );
                    });
                code_buf.clear();
            } else {
                in_code = true;
            }
            i += 1;
            continue;
        }
        if in_code {
            if !code_buf.is_empty() {
                code_buf.push('\n');
            }
            code_buf.push_str(lines[i]);
            i += 1;
            continue;
        }
        if trimmed.is_empty() {
            ui.add_space(3.0);
            i += 1;
            continue;
        }
        if trimmed == "---" || trimmed == "***" || trimmed == "___" {
            ui.separator();
            i += 1;
            continue;
        }
        let hashes = trimmed.chars().take_while(|&c| c == '#').count();
        if (1..=4).contains(&hashes) && trimmed.chars().nth(hashes) == Some(' ') {
            let heading = trimmed[hashes + 1..].trim();
            let size = if hashes <= 2 { 14.0 } else { 12.5 };
            ui.label(markdown_inline_job(heading, size, true, pz().text));
            i += 1;
            continue;
        }
        if let Some(quote) = trimmed.strip_prefix('>') {
            ui.horizontal(|ui| {
                ui.label(RichText::new("│").strong().color(pz().accent));
                ui.label(markdown_inline_job(quote.trim_start(), 12.0, false, pz().text2));
            });
            i += 1;
            continue;
        }
        if let Some(bullet) = trimmed
            .strip_prefix("- ")
            .or_else(|| trimmed.strip_prefix("* "))
            .or_else(|| trimmed.strip_prefix("+ "))
        {
            ui.horizontal(|ui| {
                ui.label(RichText::new("•").strong().color(pz().accent));
                ui.label(markdown_inline_job(bullet, 12.0, false, pz().text));
            });
            i += 1;
            continue;
        }
        if let Some(dot) = trimmed.find(". ") {
            if dot > 0 && trimmed[..dot].chars().all(|c| c.is_ascii_digit()) {
                let num = &trimmed[..=dot];
                let item = &trimmed[dot + 2..];
                ui.horizontal(|ui| {
                    ui.label(RichText::new(num).size(11.5).strong().color(pz().muted));
                    ui.label(markdown_inline_job(item, 12.0, false, pz().text));
                });
                i += 1;
                continue;
            }
        }
        ui.label(markdown_inline_job(lines[i], 12.0, false, pz().text));
        i += 1;
    }

    if in_code && !code_buf.is_empty() {
        egui::Frame::NONE
            .fill(pz().surface)
            .stroke(egui::Stroke::new(1.0_f32, pz().border_soft))
            .corner_radius(egui::CornerRadius::same(8))
            .inner_margin(egui::Margin::symmetric(10, 7))
            .show(ui, |ui| {
                ui.label(
                    RichText::new(code_buf.trim_end())
                        .size(11.0)
                        .monospace()
                        .color(pz().text),
                );
            });
    }

    if streaming {
        ui.label(RichText::new("▌").size(12.0).color(pz().accent));
    }
}

fn markdown_inline_job(
    text: &str,
    base_size: f32,
    force_bold: bool,
    base_color: Color32,
) -> egui::text::LayoutJob {
    let mut job = egui::text::LayoutJob::default();
    let bytes = text.as_bytes();
    let mut i = 0;
    let mut plain_start = 0;

    let push_plain = |job: &mut egui::text::LayoutJob, s: &str| {
        if s.is_empty() {
            return;
        }
        let font = egui::FontId::proportional(base_size);
        let format = egui::TextFormat {
            font_id: font,
            color: base_color,
            ..Default::default()
        };
        if force_bold {
            let mut f = format;
            f.extra_letter_spacing = 0.2;
            job.append(s, 0.0, f);
        } else {
            job.append(s, 0.0, format);
        }
    };

    while i < bytes.len() {
        if bytes[i] == b'`' {
            if let Some(end) = text[i + 1..].find('`') {
                push_plain(&mut job, &text[plain_start..i]);
                let code = &text[i + 1..i + 1 + end];
                job.append(
                    code,
                    0.0,
                    egui::TextFormat {
                        font_id: egui::FontId::monospace((base_size - 0.5).max(10.0)),
                        color: base_color,
                        background: pz().surface,
                        ..Default::default()
                    },
                );
                i = i + 1 + end + 1;
                plain_start = i;
                continue;
            }
        }
        if text[i..].starts_with("**") {
            if let Some(end) = text[i + 2..].find("**") {
                push_plain(&mut job, &text[plain_start..i]);
                let bold = &text[i + 2..i + 2 + end];
                job.append(
                    bold,
                    0.0,
                    egui::TextFormat {
                        font_id: egui::FontId::proportional(base_size),
                        color: pz().text,
                        extra_letter_spacing: 0.2,
                        ..Default::default()
                    },
                );
                i = i + 2 + end + 2;
                plain_start = i;
                continue;
            }
        }
        let ch_len = text[i..].chars().next().map(|c| c.len_utf8()).unwrap_or(1);
        i += ch_len;
    }
    push_plain(&mut job, &text[plain_start..]);
    job
}

fn format_credit_str(raw: &str) -> String {
    let trimmed = raw.trim();
    let Ok(n) = trimmed.parse::<i64>() else {
        return trimmed.to_string();
    };
    let sign = if n < 0 { "-" } else { "" };
    let digits = n.unsigned_abs().to_string();
    let mut out = String::with_capacity(digits.len() + digits.len() / 3);
    for (idx, ch) in digits.chars().rev().enumerate() {
        if idx > 0 && idx % 3 == 0 {
            out.push(',');
        }
        out.push(ch);
    }
    format!("{sign}{}", out.chars().rev().collect::<String>())
}

fn draw_qr_code(ui: &mut egui::Ui, data: &str, size: f32) {
    let Ok(code) = qrcode::QrCode::new(data.as_bytes()) else {
        ui.label(
            RichText::new("QR unavailable — copy the invoice below")
                .size(10.5)
                .color(pz().muted),
        );
        return;
    };
    let width = code.width();
    let quiet = 2usize;
    let total = width + quiet * 2;
    let (rect, _) = ui.allocate_exact_size(egui::vec2(size, size), egui::Sense::hover());
    let painter = ui.painter();
    painter.rect_filled(rect, egui::CornerRadius::same(12), Color32::WHITE);
    let cell = size / total as f32;
    for y in 0..width {
        for x in 0..width {
            if code[(x, y)] == qrcode::Color::Dark {
                let min = egui::pos2(
                    rect.min.x + (x + quiet) as f32 * cell,
                    rect.min.y + (y + quiet) as f32 * cell,
                );
                let max = egui::pos2(min.x + cell.ceil(), min.y + cell.ceil());
                painter.rect_filled(egui::Rect::from_min_max(min, max), 0.0, Color32::BLACK);
            }
        }
    }
}

/// Launch the shared PocketZap desktop application.
///
/// Opens (or creates) the platform SQLite database, falls back to in-memory
/// storage when the file cannot be opened, and runs the egui event loop.
pub fn run_desktop_app() -> Result<(), String> {
    let (core, db_label) = open_core()?;
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([1200.0, 820.0])
            .with_min_inner_size([900.0, 600.0])
            .with_title("PocketZap")
            .with_icon(egui::IconData {
                rgba: BRAND_ICON_RGBA.to_vec(),
                width: BRAND_ICON_SIZE as u32,
                height: BRAND_ICON_SIZE as u32,
            }),
        ..Default::default()
    };
    eframe::run_native(
        "PocketZap",
        options,
        Box::new(move |_cc| Ok(Box::new(DesktopApp::new(core, db_label)))),
    )
    .map_err(|error| error.to_string())
}
