package space.bitos.pocketzap.feature.settings

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.ai.AiApiKey
import space.bitos.pocketzap.core.ai.AiApiKeyApp
import space.bitos.pocketzap.core.ai.AiClient
import space.bitos.pocketzap.core.rustbridge.AuthInfo
import space.bitos.pocketzap.core.rustbridge.AutoSyncCoordinator
import space.bitos.pocketzap.core.rustbridge.AssetPosition
import space.bitos.pocketzap.core.rustbridge.AssetSubtypes
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.CoreStatus
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.PriceQuote
import space.bitos.pocketzap.core.rustbridge.ProfileMetadata
import space.bitos.pocketzap.core.rustbridge.RelayStatus
import space.bitos.pocketzap.core.rustbridge.SyncStatus
import space.bitos.pocketzap.core.rustbridge.SyncedPreferences
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.security.SecretVault
import space.bitos.pocketzap.core.security.UnlockPreferences
import space.bitos.pocketzap.core.ui.formatAmount

data class SettingsUiState(
    val loading: Boolean = true,
    val coreAvailable: Boolean = true,
    val error: String? = null,
    val message: String? = null,
    val authInfo: AuthInfo = AuthInfo(),
    val profileName: String = "",
    val profileAbout: String = "",
    val profilePicture: String = "",
    val profileNip05: String = "",
    val profileLud16: String = "",
    val profilePublishing: Boolean = false,
    val coreStatus: CoreStatus = CoreStatus(),
    val relays: List<String> = emptyList(),
    val relayStatuses: List<RelayStatus> = emptyList(),
    val priceCurrency: String = "USD",
    val showFiat: Boolean = true,
    val rateSource: String = "auto",
    val manualRate: Double = 0.0,
    val manualRateInput: String = "",
    val satsInput: String = "",
    val fiatInput: String = "",
    val conversionResult: String = "",
    val quotes: List<PriceQuote> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus(),
    val syncedPreferences: SyncedPreferences? = null,
    val generatedNsec: String? = null,
    val storedKeyAvailable: Boolean = false,
    val remoteSessionAvailable: Boolean = false,
    val encryptedStorageAvailable: Boolean = true,
    val requireUnlock: Boolean = false,
    val loggedOut: Boolean = false,
    val dataErased: Boolean = false,
    val backupText: String = "",
    val restoreText: String = "",
    val categories: List<Category> = emptyList(),
    val accounts: List<LedgerAccount> = emptyList(),
    val accountBalances: Map<String, Double> = emptyMap(),
    val assets: List<InvestmentAsset> = emptyList(),
    val assetPositions: Map<String, AssetPosition> = emptyMap(),
    val newCategoryName: String = "",
    val newCategoryIcon: String = "🏷️",
    val newCategoryColor: String = "#8C8C8C",
    val newCategoryType: String = "expense",
    val aiBalance: String? = null,
    val apiKeys: List<AiApiKey> = emptyList(),
    val apiKeyApps: List<AiApiKeyApp> = emptyList(),
    val apiKeysLoading: Boolean = false,
    val apiKeyError: String? = null,
    val createdApiKey: String? = null,
    val nwcConnected: Boolean = false,
    val nwcLabel: String = "",
    val nwcBalanceSats: Long? = null,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val vault = SecretVault.create(application)
    private val aiClient = AiClient(repository, vault)
    private val unlockPreferences = UnlockPreferences.create(application)
    private val settingsPreferences = SettingsPreferences.create(application)

    var state by mutableStateOf(
        SettingsUiState(
            coreAvailable = repository.isCoreAvailable,
            storedKeyAvailable = vault.hasNsec() || vault.hasRemoteSession(),
            remoteSessionAvailable = vault.hasRemoteSession(),
            encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            requireUnlock = unlockPreferences.requireUnlock,
            profileName = settingsPreferences.profileName,
            profileAbout = settingsPreferences.profileAbout,
            profilePicture = settingsPreferences.profilePicture,
            profileNip05 = settingsPreferences.profileNip05,
            profileLud16 = settingsPreferences.profileLud16,
            priceCurrency = settingsPreferences.priceCurrency,
            showFiat = settingsPreferences.showFiat,
            rateSource = settingsPreferences.rateSource,
            manualRate = settingsPreferences.manualRate,
            manualRateInput = settingsPreferences.manualRate.takeIf { it > 0 }?.toString().orEmpty(),
        ),
    )
        private set

    init {
        load()
        viewModelScope.launch {
            AutoSyncCoordinator.events.collect { event ->
                if (event.merged > 0) {
                    load()
                } else {
                    val latestSync = runCatching { repository.syncStatus() }.getOrNull() ?: return@collect
                    state = state.copy(syncStatus = latestSync)
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            try {
                val authInfo = repository.authInfo()
                val coreStatus = repository.coreStatus()
                val relays = repository.relays()
                val quotes = repository.cachedPrices()
                val syncStatus = repository.syncStatus()
                val categories = repository.categories()
                val accounts = repository.accounts()
                val accountBalances = repository.accountBalances().associate { it.accountId to it.balance }
                val assets = repository.assets()
                val assetPositions = repository.assetPositions().associateBy { it.assetId }
                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    authInfo = authInfo,
                    coreStatus = coreStatus,
                    relays = relays,
                    quotes = quotes,
                    syncStatus = syncStatus,
                    categories = categories,
                    accounts = accounts,
                    accountBalances = accountBalances,
                    assets = assets,
                    assetPositions = assetPositions,
                    storedKeyAvailable = vault.hasNsec() || vault.hasRemoteSession(),
                    remoteSessionAvailable = vault.hasRemoteSession(),
                    encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
                    requireUnlock = unlockPreferences.requireUnlock,
                    nwcConnected = vault.hasNwcUri(),
                    nwcLabel = vault.readNwcUri()?.let { uri ->
                        runCatching { repository.nwcInfo(uri) }.getOrNull()?.let { info ->
                            info.lud16?.takeIf { it.isNotBlank() } ?: "${info.walletPubkey.take(12)}…"
                        }
                    }.orEmpty(),
                )
                if (authInfo.authenticated) {
                    viewModelScope.launch { refreshProfile() }
                    if (aiClient.hasSession) {
                        val aiBalance = runCatching { aiClient.balance().balanceUnits }.getOrNull()
                        state = state.copy(aiBalance = aiBalance)
                    }
                }
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load settings",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun clearMessage() {
        state = state.copy(message = null, error = null)
    }

    fun dismissGeneratedNsec() {
        state = state.copy(generatedNsec = null)
    }

    fun refreshProfile() {
        if (!state.authInfo.authenticated) return
        viewModelScope.launch {
            try {
                val remote = repository.fetchProfile()
                if (remote.name.isBlank() && remote.displayName.isBlank() &&
                    remote.about.isBlank() && remote.picture.isBlank() &&
                    remote.nip05.isBlank() && remote.lud16.isBlank()
                ) {
                    return@launch
                }
                val name = state.profileName.ifBlank {
                    remote.name.ifBlank { remote.displayName }
                }
                val about = state.profileAbout.ifBlank { remote.about }
                val picture = state.profilePicture.ifBlank { remote.picture }
                val nip05 = state.profileNip05.ifBlank { remote.nip05 }
                val lud16 = state.profileLud16.ifBlank { remote.lud16 }
                settingsPreferences.profileName = name
                settingsPreferences.profileAbout = about
                settingsPreferences.profilePicture = picture
                settingsPreferences.profileNip05 = nip05
                settingsPreferences.profileLud16 = lud16
                state = state.copy(
                    profileName = name,
                    profileAbout = about,
                    profilePicture = picture,
                    profileNip05 = nip05,
                    profileLud16 = lud16,
                )
            } catch (_: Throwable) {
                // Profile fetch is best-effort; the local profile stays usable.
            }
        }
    }

    fun saveProfile(
        name: String,
        about: String,
        picture: String,
        nip05: String,
        lud16: String,
    ) {
        val cleanName = name.trim()
        val cleanAbout = about.trim()
        val cleanPicture = picture.trim()
        val cleanNip05 = nip05.trim()
        val cleanLud16 = lud16.trim()
        settingsPreferences.profileName = cleanName
        settingsPreferences.profileAbout = cleanAbout
        settingsPreferences.profilePicture = cleanPicture
        settingsPreferences.profileNip05 = cleanNip05
        settingsPreferences.profileLud16 = cleanLud16
        state = state.copy(
            profileName = cleanName,
            profileAbout = cleanAbout,
            profilePicture = cleanPicture,
            profileNip05 = cleanNip05,
            profileLud16 = cleanLud16,
            message = if (state.authInfo.authenticated) {
                "Publishing profile to Nostr…"
            } else {
                "Profile saved on this device"
            },
        )
        if (!state.authInfo.authenticated) return

        viewModelScope.launch {
            state = state.copy(profilePublishing = true)
            try {
                val result = repository.publishProfile(
                    ProfileMetadata(
                        name = cleanName,
                        displayName = cleanName,
                        about = cleanAbout,
                        picture = cleanPicture,
                        nip05 = cleanNip05,
                        lud16 = cleanLud16,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                state = state.copy(
                    profilePublishing = false,
                    message = if (result.published > 0) {
                        "Profile published to Nostr"
                    } else {
                        "Profile saved on this device — relays did not confirm"
                    },
                )
            } catch (t: Throwable) {
                state = state.copy(
                    profilePublishing = false,
                    message = "Profile saved on this device — publish will retry when online",
                    error = null,
                )
            }
        }
    }

    fun setRequireUnlock(enabled: Boolean) {
        unlockPreferences.requireUnlock = enabled
        state = state.copy(
            requireUnlock = enabled,
            message = if (enabled) {
                "App unlock is on. Face, fingerprint or device PIN is required at launch."
            } else {
                "App unlock is off. PocketZap opens directly while the device is unlocked."
            },
            error = null,
        )
    }

    fun storedSecret(): String? = vault.readNsec()

    /** OpenAI-compatible base URL for the CLI setup card. */
    val apiKeyBaseUrl: String
        get() = aiClient.apiKeyBaseUrl

    fun loadApiKeys() {
        state = state.copy(apiKeysLoading = true, apiKeyError = null)
        viewModelScope.launch {
            try {
                val result = aiClient.listApiKeys()
                state = state.copy(
                    apiKeys = result.keys,
                    apiKeyApps = result.availableApps,
                    apiKeysLoading = false,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                state = state.copy(
                    apiKeysLoading = false,
                    apiKeyError = e.message ?: "Could not load API keys",
                )
            }
        }
    }

    fun createApiKey(name: String, appId: String, expiresInDays: Int?) {
        viewModelScope.launch {
            try {
                val result = aiClient.createApiKey(name, appId, expiresInDays)
                state = state.copy(createdApiKey = result.apiKey, apiKeyError = null)
                showMessage("API key created")
                loadApiKeys()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                setError(e.message ?: "Could not create API key")
            }
        }
    }

    fun revokeApiKey(id: String) {
        viewModelScope.launch {
            try {
                aiClient.revokeApiKey(id)
                showMessage("API key revoked")
                loadApiKeys()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                setError(e.message ?: "Could not revoke API key")
            }
        }
    }

    fun clearCreatedApiKey() {
        state = state.copy(createdApiKey = null)
    }

    fun showMessage(message: String) {
        state = state.copy(message = message, error = null)
    }

    fun setError(message: String) {
        state = state.copy(error = message)
    }

    fun setPriceCurrency(currency: String) {
        val normalized = currency.uppercase().ifBlank { "USD" }
        settingsPreferences.priceCurrency = normalized
        state = state.copy(priceCurrency = normalized, conversionResult = "")
    }

    fun setShowFiat(enabled: Boolean) {
        settingsPreferences.showFiat = enabled
        state = state.copy(showFiat = enabled)
    }

    fun setRateSource(source: String) {
        val normalized = if (source == "manual") "manual" else "auto"
        settingsPreferences.rateSource = normalized
        state = state.copy(rateSource = normalized, conversionResult = "")
    }

    fun setManualRate(value: String) {
        val parsed = value.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        settingsPreferences.manualRate = parsed
        state = state.copy(manualRate = parsed, manualRateInput = value, conversionResult = "")
    }

    fun setSatsInput(value: String) {
        state = state.copy(satsInput = value)
    }

    fun setFiatInput(value: String) {
        state = state.copy(fiatInput = value)
    }

    fun convertSats() {
        val rate = effectiveRate()
        val sats = state.satsInput.toLongOrNull()
        if (rate <= 0.0 || sats == null) {
            state = state.copy(error = "Enter sats and a valid BTC rate first")
            return
        }
        viewModelScope.launch {
            try {
                val value = repository.satsToFiat(sats, rate)
                state = state.copy(
                    conversionResult = "$sats sats = ${formatAmount(value, state.priceCurrency)}",
                    error = null,
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not convert sats")
            }
        }
    }

    fun convertFiat() {
        val rate = effectiveRate()
        val fiat = state.fiatInput.toDoubleOrNull()
        if (rate <= 0.0 || fiat == null) {
            state = state.copy(error = "Enter a fiat amount and a valid BTC rate first")
            return
        }
        viewModelScope.launch {
            try {
                val sats = repository.fiatToSats(fiat, rate)
                state = state.copy(
                    conversionResult = "${formatAmount(fiat, state.priceCurrency)} = ${sats.toLong()} sats",
                    error = null,
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not convert fiat")
            }
        }
    }

    private fun effectiveRate(): Double {
        if (state.rateSource == "manual" && state.manualRate > 0.0) return state.manualRate
        return state.quotes.firstOrNull {
            it.currency.equals(state.priceCurrency, ignoreCase = true)
        }?.btcRate ?: 0.0
    }

    fun importNsec(secret: String) {
        if (secret.isBlank()) {
            state = state.copy(error = "Paste an nsec or hex secret key first")
            return
        }
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                repository.importAccount(secret.trim(), claimGuest = true)
                vault.clearRemoteSession()
                vault.saveNsec(secret.trim())
                runCatching { aiClient.logout() }.onFailure { vault.clearAiSession() }
                val authInfo = repository.authInfo()
                val coreStatus = repository.coreStatus()
                state = state.copy(
                    authInfo = authInfo,
                    coreStatus = coreStatus,
                    storedKeyAvailable = true,
                    remoteSessionAvailable = false,
                    message = "Identity imported and stored in the Keystore vault",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not import identity")
            }
        }
    }

    fun generateAccount() {
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val credentials = repository.generateAccount()
                val nsec = credentials.nsec
                if (nsec.isNullOrBlank()) {
                    state = state.copy(error = "Core did not return a new nsec")
                    return@launch
                }
                vault.clearRemoteSession()
                vault.saveNsec(nsec)
                runCatching { aiClient.logout() }.onFailure { vault.clearAiSession() }
                val authInfo = repository.authInfo()
                val coreStatus = repository.coreStatus()
                state = state.copy(
                    authInfo = authInfo,
                    coreStatus = coreStatus,
                    generatedNsec = nsec,
                    storedKeyAvailable = true,
                    remoteSessionAvailable = false,
                    message = "New identity generated. Store the nsec before leaving this screen.",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not generate identity")
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                repository.logout()
            } catch (_: Throwable) {
                // Local logout still clears the vault even if the core signer is absent.
            }
            vault.clear()
            state = state.copy(
                authInfo = AuthInfo(),
                coreStatus = CoreStatus(),
                generatedNsec = null,
                storedKeyAvailable = false,
                remoteSessionAvailable = false,
                loggedOut = true,
                message = "Logged out. The local signing key and nsec were removed.",
            )
        }
    }

    fun consumeLogout() {
        state = state.copy(loggedOut = false)
    }

    fun eraseAllData() {
        viewModelScope.launch {
            try {
                repository.eraseAllData()
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not erase local data")
                return@launch
            }
            vault.clear()
            settingsPreferences.reset()
            state = state.copy(
                authInfo = AuthInfo(),
                coreStatus = CoreStatus(),
                relays = emptyList(),
                relayStatuses = emptyList(),
                profileName = "",
                profileAbout = "",
                profilePicture = "",
                profileNip05 = "",
                profileLud16 = "",
                priceCurrency = "USD",
                showFiat = true,
                rateSource = "auto",
                manualRate = 0.0,
                manualRateInput = "",
                satsInput = "",
                fiatInput = "",
                conversionResult = "",
                quotes = emptyList(),
                syncStatus = SyncStatus(),
                categories = emptyList(),
                accounts = emptyList(),
                accountBalances = emptyMap(),
                assets = emptyList(),
                assetPositions = emptyMap(),
                generatedNsec = null,
                storedKeyAvailable = false,
                remoteSessionAvailable = false,
                dataErased = true,
                message = "All local data erased. Guest workspace reset.",
            )
        }
    }

    fun consumeDataErased() {
        state = state.copy(dataErased = false)
    }

    fun addRelay(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            try {
                val relays = repository.addRelay(url.trim())
                state = state.copy(relays = relays, message = "Relay added")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not add relay")
            }
        }
    }

    fun removeRelay(url: String) {
        viewModelScope.launch {
            try {
                val relays = repository.removeRelay(url)
                state = state.copy(relays = relays, message = "Relay removed")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not remove relay")
            }
        }
    }

    fun probeRelays() {
        viewModelScope.launch {
            try {
                val statuses = repository.probeRelays()
                state = state.copy(
                    relayStatuses = statuses,
                    message = "Probed ${statuses.size} relay(s)",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not probe relays")
            }
        }
    }

    fun refreshPrice() {
        viewModelScope.launch {
            try {
                repository.refreshPrice(state.priceCurrency.ifBlank { "USD" })
                val quotes = repository.cachedPrices()
                state = state.copy(quotes = quotes, message = "BTC price refreshed")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not refresh BTC price")
            }
        }
    }

    fun refreshSyncStatus() {
        viewModelScope.launch {
            try {
                state = state.copy(syncStatus = repository.syncStatus())
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not refresh sync status")
            }
        }
    }

    fun refreshCategories() {
        viewModelScope.launch {
            try {
                state = state.copy(categories = repository.categories())
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not load categories")
            }
        }
    }

    fun setNewCategoryName(value: String) {
        state = state.copy(newCategoryName = value)
    }

    fun setNewCategoryIcon(value: String) {
        state = state.copy(newCategoryIcon = value)
    }

    fun setNewCategoryColor(value: String) {
        state = state.copy(newCategoryColor = value)
    }

    fun setNewCategoryType(value: String) {
        state = state.copy(newCategoryType = value)
    }

    fun addCategory() {
        val name = state.newCategoryName.trim()
        if (name.isEmpty()) {
            state = state.copy(error = "Category name is required")
            return
        }
        viewModelScope.launch {
            try {
                val category = Category(
                    id = newRecordId("custom"),
                    owner = "",
                    name = name,
                    icon = state.newCategoryIcon.ifBlank { "🏷️" },
                    color = state.newCategoryColor.ifBlank { "#8C8C8C" },
                    type = state.newCategoryType,
                    isCustom = true,
                )
                repository.upsertCategory(category)
                state = state.copy(
                    categories = repository.categories(),
                    newCategoryName = "",
                    message = "Category created",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not create category")
            }
        }
    }

    fun saveCategory(
        existing: Category?,
        name: String,
        icon: String,
        color: String,
        type: String,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            state = state.copy(error = "Category name is required")
            return
        }
        viewModelScope.launch {
            try {
                val base = existing ?: Category(
                    id = newRecordId("custom"),
                    isCustom = true,
                )
                val category = base.copy(
                    name = trimmed,
                    icon = icon.ifBlank { "🏷️" },
                    color = color.ifBlank { "#8C8C8C" },
                    type = type,
                    isCustom = true,
                )
                repository.upsertCategory(category)
                state = state.copy(
                    categories = repository.categories(),
                    newCategoryName = "",
                    message = if (existing == null) "Category created" else "Category updated",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save category")
            }
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteCategory(id)
                state = state.copy(
                    categories = repository.categories(),
                    message = "Category deleted",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete category")
            }
        }
    }

    fun addAccount(name: String, currency: String, openingBalance: String) {
        saveAccount(null, name, currency, openingBalance)
    }

    fun saveAccount(
        existing: LedgerAccount?,
        name: String,
        currency: String,
        openingBalance: String,
        makeDefault: Boolean = false,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            state = state.copy(error = "Account name is required")
            return
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val base = existing ?: LedgerAccount(
                    id = newRecordId("acc"),
                    isDefault = state.accounts.isEmpty(),
                    createdAt = now,
                )
                val saved = repository.upsertAccount(
                    base.copy(
                        name = trimmed,
                        currency = currency.uppercase().ifBlank { "SATS" },
                        openingBalance = openingBalance.toDoubleOrNull() ?: 0.0,
                        updatedAt = now,
                    ),
                )
                if (makeDefault) repository.setDefaultAccount(saved.id)
                state = state.copy(
                    accounts = repository.accounts(),
                    accountBalances = repository.accountBalances()
                        .associate { it.accountId to it.balance },
                    message = if (existing == null) "Account added" else "Account updated",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save account")
            }
        }
    }

    fun deleteAccount(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAccount(id)
                state = state.copy(
                    accounts = repository.accounts(),
                    accountBalances = repository.accountBalances()
                        .associate { it.accountId to it.balance },
                    message = "Account deleted",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete account")
            }
        }
    }

    fun addAsset(name: String, subtype: String, symbol: String) {
        saveAsset(null, name, subtype, symbol)
    }

    fun saveAsset(
        existing: InvestmentAsset?,
        name: String,
        subtype: String,
        symbol: String,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            state = state.copy(error = "Asset name is required")
            return
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val base = existing ?: InvestmentAsset(
                    id = newRecordId("ast"),
                    createdAt = now,
                )
                repository.upsertAsset(
                    base.copy(
                        name = trimmed,
                        subtype = subtype.ifBlank { AssetSubtypes.CRYPTO },
                        symbol = symbol.trim().uppercase(),
                        updatedAt = now,
                    ),
                )
                state = state.copy(
                    assets = repository.assets(),
                    assetPositions = repository.assetPositions().associateBy { it.assetId },
                    message = if (existing == null) "Asset added" else "Asset updated",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save asset")
            }
        }
    }

    fun deleteAsset(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAsset(id)
                state = state.copy(
                    assets = repository.assets(),
                    assetPositions = repository.assetPositions().associateBy { it.assetId },
                    message = "Asset deleted",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete asset")
            }
        }
    }

    fun setBackupText(value: String) {
        state = state.copy(backupText = value)
    }

    fun setRestoreText(value: String) {
        state = state.copy(restoreText = value)
    }

    fun exportBackup() {
        viewModelScope.launch {
            try {
                val result = repository.exportBackup()
                state = state.copy(
                    backupText = result.ciphertext,
                    message = "Encrypted backup exported (${result.counts.values.sum()} records)",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Backup export failed")
            }
        }
    }

    fun importBackup() {
        val payload = state.restoreText.trim()
        if (payload.isEmpty()) return
        viewModelScope.launch {
            try {
                val report = repository.importBackup(payload)
                state = state.copy(
                    restoreText = "",
                    message = "Restored ${report.imported} records",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Backup import failed")
            }
        }
    }

    fun flush() {
        viewModelScope.launch {
            try {
                val report = repository.syncFlush()
                state = state.copy(
                    syncStatus = repository.syncStatus(),
                    message = "Flush: ${report.published} published, ${report.failed} failed, " +
                        "${report.pending} pending" +
                        if (report.error.isBlank()) "" else " · ${report.error}",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Flush failed")
            }
        }
    }

    fun pull() {
        viewModelScope.launch {
            try {
                val report = repository.syncPull()
                val prefs = if (report.merged > 0) runCatching { repository.getPreferences() }.getOrNull() else null
                state = state.copy(
                    syncStatus = repository.syncStatus(),
                    syncedPreferences = prefs ?: state.syncedPreferences,
                    message = "Pull: ${report.fetched} fetched, ${report.merged} merged" +
                        if (report.error.isBlank()) "" else " · ${report.error}",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Pull failed")
            }
        }
    }

    fun pullZaps() {
        viewModelScope.launch {
            try {
                val report = repository.syncPullZaps()
                state = state.copy(
                    syncStatus = repository.syncStatus(),
                    message = "Zap pull: ${report.fetched} fetched, ${report.merged} merged" +
                        if (report.error.isBlank()) "" else " · ${report.error}",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Zap pull failed")
            }
        }
    }

    fun retryNow() {
        viewModelScope.launch {
            try {
                val report = repository.syncRetryNow()
                state = state.copy(
                    syncStatus = repository.syncStatus(),
                    message = "Retry: ${report.published} published, ${report.failed} failed",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Retry failed")
            }
        }
    }

    fun syncNip65Relays() {
        viewModelScope.launch {
            try {
                val updated = repository.pullNip65Relays()
                state = state.copy(
                    relays = updated,
                    message = "NIP-65 relays synced (${updated.size})",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "NIP-65 relay sync failed")
            }
        }
    }

    fun exportCsv() {
        viewModelScope.launch {
            try {
                val csv = repository.exportTransactionsCsv()
                state = state.copy(
                    backupText = csv,
                    message = "CSV exported (${csv.lines().size - 1} rows)",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "CSV export failed")
            }
        }
    }

    fun connectNwc(uri: String) {
        viewModelScope.launch {
            try {
                val info = repository.nwcInfo(uri)
                vault.saveNwcUri(uri)
                val label = info.lud16?.takeIf { it.isNotBlank() }
                    ?: "${info.walletPubkey.take(12)}…"
                state = state.copy(
                    nwcConnected = true,
                    nwcLabel = label,
                    message = "NWC wallet connected",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Invalid NWC URI")
            }
        }
    }

    fun refreshNwcBalance() {
        val uri = vault.readNwcUri() ?: return
        viewModelScope.launch {
            try {
                val sats = repository.nwcBalanceSats(uri)
                state = state.copy(
                    nwcBalanceSats = sats,
                    message = "NWC balance: $sats sats",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not fetch NWC balance")
            }
        }
    }

    fun syncNwc() {
        val uri = vault.readNwcUri() ?: return
        viewModelScope.launch {
            try {
                val satsAccountId = state.accounts.firstOrNull { it.currency == "SATS" }?.id
                val report = repository.nwcSyncTransactions(uri, accountId = satsAccountId)
                state = state.copy(
                    message = "NWC synced: ${report.merged} new (${report.fetched} fetched)",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "NWC sync failed")
            }
        }
    }

    fun disconnectNwc() {
        vault.clearNwcUri()
        state = state.copy(
            nwcConnected = false,
            nwcLabel = "",
            nwcBalanceSats = null,
            message = "NWC wallet disconnected",
        )
    }

    fun saveSyncedPreferences(appLang: String? = null, hideBalances: Boolean? = null) {
        viewModelScope.launch {
            runCatching {
                repository.savePreferences(appLang = appLang, hideBalances = hideBalances)
            }
        }
    }
}
