package com.orb.assistant.security.app

/**
 * Access level granted to a specific application package.
 */
enum class AccessLevel {
    /** All currently enabled features may be used while this app is in the foreground. */
    FULL,

    /** Only read-only features (screen.read, notification.read, app.launch) are allowed. */
    READ_ONLY,

    /** No features that interact with this app are allowed. */
    BLOCKED,

    /** User-defined subset of features. */
    CUSTOM
}

enum class AppCategory {
    BANKING,
    PAYMENT,
    CRYPTO,
    MESSAGING,
    EMAIL,
    SOCIAL,
    WORK,
    DEVELOPER,
    SYSTEM,
    SECURITY,
    MEDIA,
    SHOPPING,
    BROWSER,
    UTILITY,
    UNKNOWN
}

data class AppPolicy(
    val packageName: String,
    val label: String = packageName,
    val category: AppCategory = AppCategory.UNKNOWN,
    val accessLevel: AccessLevel = AccessLevel.FULL,
    /** Only used when accessLevel == CUSTOM */
    val allowedFeatures: Set<String> = emptySet(),
    val isSystemApp: Boolean = false,
    val userModified: Boolean = false
)

/**
 * Default classifications for common apps.
 * These are starting points — the user can override any of them.
 */
object DefaultAppPolicies {

    private fun blocked(pkg: String, label: String, category: AppCategory) =
        AppPolicy(pkg, label, category, AccessLevel.BLOCKED)

    private fun readOnly(pkg: String, label: String, category: AppCategory) =
        AppPolicy(pkg, label, category, AccessLevel.READ_ONLY)

    private fun full(pkg: String, label: String, category: AppCategory) =
        AppPolicy(pkg, label, category, AccessLevel.FULL)

    private fun custom(pkg: String, label: String, category: AppCategory, features: Set<String>) =
        AppPolicy(pkg, label, category, AccessLevel.CUSTOM, features)

    val DEFAULTS: List<AppPolicy> = listOf(
        // BANKING — blocked by default
        blocked("com.chase.sig.android", "Chase", AppCategory.BANKING),
        blocked("com.bankofamerica.mobile", "Bank of America", AppCategory.BANKING),
        blocked("com.wellsFargo.mobile", "Wells Fargo", AppCategory.BANKING),
        blocked("com.citi.citimobile", "Citi", AppCategory.BANKING),
        blocked("com.capitalone.mobile", "Capital One", AppCategory.BANKING),
        blocked("com.americanexpress.android.acctsvcs.us", "Amex", AppCategory.BANKING),
        blocked("com.discover.mobile", "Discover", AppCategory.BANKING),
        blocked("com.barclays.android.barclaysmobilebanking", "Barclays", AppCategory.BANKING),
        blocked("com.hsbc.hsbcandroid", "HSBC", AppCategory.BANKING),
        blocked("com.td.bank", "TD Bank", AppCategory.BANKING),
        blocked("com.pnc.mobile", "PNC", AppCategory.BANKING),
        blocked("com.usbank.mobilebanking", "US Bank", AppCategory.BANKING),

        // PAYMENT — blocked
        blocked("com.paypal.android.p2pmobile", "PayPal", AppCategory.PAYMENT),
        blocked("com.venmo", "Venmo", AppCategory.PAYMENT),
        blocked("com.squareup.cash", "Cash App", AppCategory.PAYMENT),
        blocked("com.google.android.apps.nbu.paisa.user", "Google Pay", AppCategory.PAYMENT),
        blocked("com.phonepe.app", "PhonePe", AppCategory.PAYMENT),
        blocked("net.one97.paytm", "Paytm", AppCategory.PAYMENT),
        blocked("in.org.npci.upiapp", "BHIM", AppCategory.PAYMENT),
        blocked("com.dreamplug.androidapp", "CRED", AppCategory.PAYMENT),

        // INDIA — banks, brokers, identity (verify package names on your device)
        blocked("com.sbi.lotusintouch", "SBI YONO", AppCategory.BANKING),
        blocked("com.sbi.SBIFreedomPlus", "SBI YONO Lite", AppCategory.BANKING),
        blocked("com.snapwork.hdfc", "HDFC Bank", AppCategory.BANKING),
        blocked("com.csam.icici.bank.imobile", "ICICI iMobile", AppCategory.BANKING),
        blocked("com.axis.mobile", "Axis Mobile", AppCategory.BANKING),
        blocked("com.msf.kbank.mobile", "Kotak", AppCategory.BANKING),
        blocked("com.nextbillion.groww", "Groww", AppCategory.BANKING),
        blocked("com.zerodha.kite3", "Zerodha Kite", AppCategory.BANKING),
        blocked("com.msf.angelmobile", "Angel One", AppCategory.BANKING),
        blocked("com.digilocker.android", "DigiLocker", AppCategory.SECURITY),
        blocked("in.gov.uidai.mAadhaarPlus", "mAadhaar", AppCategory.SECURITY),

        // CRYPTO — blocked
        blocked("com.coinbase.android", "Coinbase", AppCategory.CRYPTO),
        blocked("com.binance.dev", "Binance", AppCategory.CRYPTO),
        blocked("com.kraken.android.app", "Kraken", AppCategory.CRYPTO),
        blocked("io.metamask", "MetaMask", AppCategory.CRYPTO),
        blocked("com.wallet.crypto.trustapp", "Trust Wallet", AppCategory.CRYPTO),
        blocked("exodusmovement.exodus", "Exodus", AppCategory.CRYPTO),

        // MESSAGING — read only
        readOnly("com.whatsapp", "WhatsApp", AppCategory.MESSAGING),
        readOnly("org.thoughtcrime.securesms", "Signal", AppCategory.MESSAGING),
        readOnly("org.telegram.messenger", "Telegram", AppCategory.MESSAGING),
        readOnly("com.viber.voip", "Viber", AppCategory.MESSAGING),
        readOnly("jp.naver.line.android", "Line", AppCategory.MESSAGING),
        readOnly("com.discord", "Discord", AppCategory.MESSAGING),
        readOnly("com.Slack", "Slack", AppCategory.MESSAGING),
        readOnly("com.microsoft.teams", "Teams", AppCategory.MESSAGING),

        // EMAIL — read only
        readOnly("com.google.android.gm", "Gmail", AppCategory.EMAIL),
        readOnly("com.microsoft.office.outlook", "Outlook", AppCategory.EMAIL),
        readOnly("com.yahoo.mobile.client.android.mail", "Yahoo Mail", AppCategory.EMAIL),
        readOnly("ch.protonmail.android", "Proton Mail", AppCategory.EMAIL),

        // SOCIAL — custom (read + search + notifications)
        custom(
            "com.instagram.android", "Instagram", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read", "web.search")
        ),
        custom(
            "com.facebook.katana", "Facebook", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read", "web.search")
        ),
        custom(
            "com.twitter.android", "X", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read", "web.search")
        ),
        custom(
            "com.linkedin.android", "LinkedIn", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read", "web.search")
        ),
        custom(
            "com.zhiliaoapp.musically", "TikTok", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read")
        ),
        custom(
            "com.reddit.frontpage", "Reddit", AppCategory.SOCIAL,
            setOf("screen.read", "notification.read", "web.search")
        ),

        // SYSTEM — blocked
        blocked("com.android.settings", "Settings", AppCategory.SYSTEM),
        blocked("com.google.android.permissioncontroller", "Permission Controller", AppCategory.SYSTEM),
        blocked("com.android.systemui", "System UI", AppCategory.SYSTEM),
        blocked("com.android.packageinstaller", "Package Installer", AppCategory.SYSTEM),
        blocked("com.google.android.gms", "Google Play Services", AppCategory.SYSTEM),

        // SECURITY — blocked
        blocked("com.google.android.apps.authenticator2", "Google Authenticator", AppCategory.SECURITY),
        blocked("com.authy.authy", "Authy", AppCategory.SECURITY),
        blocked("com.onepassword.android", "1Password", AppCategory.SECURITY),
        blocked("com.bitwarden", "Bitwarden", AppCategory.SECURITY),
        blocked("com.dashlane", "Dashlane", AppCategory.SECURITY),

        // BROWSER — full
        full("com.android.chrome", "Chrome", AppCategory.BROWSER),
        full("org.mozilla.firefox", "Firefox", AppCategory.BROWSER),
        full("com.microsoft.emmx", "Edge", AppCategory.BROWSER),
        full("com.opera.browser", "Opera", AppCategory.BROWSER),
        full("com.brave.browser", "Brave", AppCategory.BROWSER),
        full("com.duckduckgo.mobile.android", "DuckDuckGo", AppCategory.BROWSER),

        // UTILITY — full
        full("com.google.android.apps.maps", "Maps", AppCategory.UTILITY),
        full("com.waze", "Waze", AppCategory.UTILITY),
        full("com.google.android.GoogleCamera", "Camera", AppCategory.UTILITY),
        full("com.google.android.calculator", "Calculator", AppCategory.UTILITY),
        full("com.google.android.deskclock", "Clock", AppCategory.UTILITY)
    )

    private val byPackage: Map<String, AppPolicy> = DEFAULTS.associateBy { it.packageName }

    fun getDefault(packageName: String): AppPolicy? = byPackage[packageName]

    /**
     * Apps we have no opinion about default to READ_ONLY (deny by default for actions).
     * The user can raise any app to FULL / CUSTOM in Settings → Apps.
     */
    fun getOrDefault(packageName: String, label: String = packageName): AppPolicy {
        return byPackage[packageName] ?: AppPolicy(
            packageName = packageName,
            label = label,
            category = AppCategory.UNKNOWN,
            accessLevel = AccessLevel.READ_ONLY
        )
    }
}
