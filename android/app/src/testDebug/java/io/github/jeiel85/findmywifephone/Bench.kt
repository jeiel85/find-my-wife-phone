package io.github.jeiel85.findmywifephone

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.PeerStatus
import io.github.jeiel85.findmywifephone.crypto.Crypto
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.ui.Notifier
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStore
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * PC에서 도는 화면 시험의 바탕. 디버그 판에는 푸시 설정이 없어 이 폰은 중계에 등록되지 않고,
 * 그래서 무엇을 눌러도 밖으로 나가는 요청이 없다(Hub.send가 not_registered로 돌아온다).
 */
internal object Bench {
    const val PEER = "peer_for_test_aaaaaa"
    val app: Application get() = ApplicationProvider.getApplicationContext()

    /** 시험마다 새 앱이므로 Hub도 처음부터 다시 잇는다. */
    fun fresh(onboarded: Boolean = true) {
        Hub::class.java.getDeclaredField("context").apply { isAccessible = true }.set(Hub, null)
        FakeKeyStore.install()
        Notifier.createChannels(app)
        Hub.init(app)
        Hub.store.updateSettings { it.copy(myName = "지우", onboarded = onboarded) }
        Hub.store.upsertPeer(Peer(PEER, "엄마", "Galaxy S23", Crypto.randomBytes(32), 1_000L,
            PeerStatus(battery = 64, appVersion = BuildConfig.VERSION_CODE), System.currentTimeMillis()))
        Hub.debugShowOutgoing(PEER, null)
    }

    /** DemoActivity가 만드는 상태와, 그 다음에 여는 화면. */
    fun demo(state: String, vararg extra: Pair<String, Any>): Intent {
        val i = Intent(app, DemoActivity::class.java).putExtra("state", state)
        extra.forEach { (k, v) -> if (v is Boolean) i.putExtra(k, v) else i.putExtra(k, v.toString()) }
        Robolectric.buildActivity(DemoActivity::class.java, i).create()
        return shadowOf(app).nextStartedActivity
    }

    /** PC의 화면에는 상태 표시줄이 없다. 기기가 알려 주는 것처럼 그 두께를 알려 준다. */
    fun statusBar(activity: Activity, dp: Int) {
        val px = (dp * activity.resources.displayMetrics.density).toInt()
        val content = (activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
        ViewCompat.dispatchApplyWindowInsets(content, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px, 0, 0)).build())
    }
}

/** PC에는 안드로이드 키 저장소가 없다. 저장된 값을 잠그는 AES 키만 메모리에서 대신 내준다. */
internal class FakeKeyStore : KeyStoreSpi() {
    override fun engineLoad(s: InputStream?, p: CharArray?) = Unit
    override fun engineLoad(p: KeyStore.LoadStoreParameter?) = Unit
    override fun engineGetKey(alias: String, p: CharArray?): Key? = keys[alias]
    override fun engineGetEntry(alias: String, p: KeyStore.ProtectionParameter?): KeyStore.Entry? = keys[alias]?.let { KeyStore.SecretKeyEntry(it) }
    override fun engineContainsAlias(alias: String) = alias in keys
    override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
    override fun engineSize() = keys.size
    override fun engineGetCertificateChain(a: String?) = null
    override fun engineGetCertificate(a: String?) = null
    override fun engineGetCreationDate(a: String?) = Date(0)
    override fun engineSetKeyEntry(a: String?, k: Key?, p: CharArray?, c: Array<out Certificate>?) = Unit
    override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out Certificate>?) = Unit
    override fun engineSetCertificateEntry(a: String?, c: Certificate?) = Unit
    override fun engineDeleteEntry(a: String) { keys.remove(a) }
    override fun engineIsKeyEntry(a: String) = a in keys
    override fun engineIsCertificateEntry(a: String?) = false
    override fun engineGetCertificateAlias(c: Certificate?) = null
    override fun engineStore(s: OutputStream?, p: CharArray?) = Unit

    class Aes : KeyGeneratorSpi() {
        private var alias = ""
        override fun engineInit(r: SecureRandom?) = Unit
        override fun engineInit(p: AlgorithmParameterSpec?, r: SecureRandom?) { alias = (p as KeyGenParameterSpec).keystoreAlias }
        override fun engineInit(size: Int, r: SecureRandom?) = Unit
        override fun engineGenerateKey(): SecretKey = SecretKeySpec(ByteArray(32).also { SecureRandom().nextBytes(it) }, "AES").also { keys[alias] = it }
    }

    companion object {
        private val keys = HashMap<String, SecretKey>()
        fun install() {
            if (Security.getProvider("AndroidKeyStore") != null) return
            Security.addProvider(object : Provider("AndroidKeyStore", 1.0, "test") {
                init {
                    put("KeyStore.AndroidKeyStore", FakeKeyStore::class.java.name)
                    put("KeyGenerator.AES", Aes::class.java.name)
                }
            })
        }
    }
}
