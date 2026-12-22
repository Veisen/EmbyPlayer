package cz.embyplayer.emby

import java.security.SecureRandom
import java.util.Base64

actual fun generateSecureRemoteToken(byteLength: Int): String {
    val bytes = ByteArray(byteLength.coerceIn(16, 64))
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
