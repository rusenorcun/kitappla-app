package com.kitappla.app.data.repo

import android.content.Context
import android.net.Uri
import com.kitappla.app.core.net.ApiMessages
import com.kitappla.app.core.net.ApiResult
import com.kitappla.app.core.net.safeApiCall
import com.kitappla.app.core.net.safeResponse
import com.kitappla.app.core.net.safeUnitCall
import com.kitappla.app.data.api.ProfileApi
import com.kitappla.app.data.dto.MeDto
import com.kitappla.app.data.dto.PasswordChangeBody
import com.kitappla.app.data.dto.ProfileUpdateBody
import com.kitappla.app.data.dto.QuotaDto
import com.kitappla.app.data.dto.StudentConfirmationBody
import com.kitappla.app.data.dto.StudentEmailBody
import com.kitappla.app.data.dto.UserDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/** `/api/v1/me/student` yanıtı: güncel kullanıcı ve e-postanın gerçekten gönderilip gönderilmediği. */
data class StudentVerificationResult(val user: UserDto, val emailSent: Boolean)

@Singleton
class ProfileRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: ProfileApi,
) {
    suspend fun getProfile(): ApiResult<MeDto> = safeApiCall { api.getProfile() }

    suspend fun updateProfile(name: String, address: String?, phone: String?, school: String?): ApiResult<UserDto> =
        safeApiCall { api.updateProfile(ProfileUpdateBody(name, address, phone, school)) }

    /** Başarıda sunucunun "… adresine doğrulama bağlantısı gönderildi." metnini döndürür. */
    suspend fun resendEmailVerification(): ApiResult<String> =
        when (val r = safeApiCall { api.resendEmailVerification() }) {
            is ApiResult.Failure -> r
            is ApiResult.Success -> ApiResult.Success(r.value.message)
        }

    suspend fun changePassword(current: String, new: String, confirm: String): ApiResult<Unit> =
        safeUnitCall { api.changePassword(PasswordChangeBody(current, new, confirm)) }

    /**
     * Backend, doğrulama e-postasını gerçekten gönderip göndermediğini gövdede değil
     * `X-Student-Verification-Sent` başlığında bildirir (ör. e-posta servisi kapalıyken ya da aynı
     * hesap art arda çok denediğinde 200 döner ama e-posta atılmaz). Bu bilgiyi kaybetmeden taşımak
     * için sonucu `UserDto` yerine [StudentVerificationResult] olarak döndürür.
     */
    suspend fun verifyStudent(email: String, level: String? = null, school: String? = null): ApiResult<StudentVerificationResult> =
        when (val r = safeResponse { api.verifyStudent(StudentEmailBody(email, level, school)) }) {
            is ApiResult.Failure -> r
            is ApiResult.Success -> {
                val body = r.value.body()
                if (body == null) {
                    ApiResult.Failure(ApiMessages.EMPTY_RESPONSE, r.value.code())
                } else {
                    val sent = r.value.headers()["X-Student-Verification-Sent"]?.toBooleanStrictOrNull() ?: true
                    ApiResult.Success(StudentVerificationResult(body, sent))
                }
            }
        }

    suspend fun confirmStudent(token: String): ApiResult<UserDto> =
        safeApiCall { api.confirmStudent(StudentConfirmationBody(token)) }

    suspend fun uploadStudentDocument(uri: Uri, schoolLevel: String, documentNo: String): ApiResult<UserDto> {
        return try {
            val contentResolver = context.contentResolver
            // En fazla sınır + 1 bayt okunur: büyük dosya belleğe tümüyle alınmadan reddedilir
            val bytes = contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(MAX_DOCUMENT_BYTES + 1) }
                ?: return ApiResult.Failure("Belge okunamadı.")
            if (bytes.size > MAX_DOCUMENT_BYTES) return ApiResult.Failure("Öğrenci belgesi en fazla 5 MB olabilir.")

            // Sunucu dosya adının uzantısını içerikteki sihirli baytlarla karşılaştırır; PNG'yi "belge.jpg" diye
            // göndermek geçerli bir belgeyi reddettiriyordu. Tür, içerikten belirlenir.
            val type = DocumentType.detect(bytes)
                ?: return ApiResult.Failure("Öğrenci belgesi PDF, JPG veya PNG olmalıdır.")
            val requestFile = bytes.toRequestBody(type.mimeType.toMediaTypeOrNull())
            val filePart = MultipartBody.Part.createFormData("document", "belge.${type.extension}", requestFile)
            val levelPart = schoolLevel.toRequestBody("text/plain".toMediaTypeOrNull())
            val noPart = documentNo.toRequestBody("text/plain".toMediaTypeOrNull())

            safeApiCall { api.uploadStudentDocument(levelPart, noPart, filePart) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiResult.Failure(e.localizedMessage ?: "Belge yüklenirken bir hata oluştu.")
        }
    }

    suspend fun getQuota(): ApiResult<QuotaDto> = safeApiCall { api.getQuota() }

    private companion object {
        /** Sunucunun kabul ettiği en büyük belge (DocumentService.MAX_BYTES). */
        const val MAX_DOCUMENT_BYTES = 5 * 1024 * 1024
    }
}

/** Öğrenci belgesi türü; sunucudaki DocumentService ile aynı sihirli bayt kuralları. */
enum class DocumentType(val extension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"),
    JPG("jpg", "image/jpeg"),
    PNG("png", "image/png");

    companion object {
        private val PDF_HEADER = byteArrayOf(0x25, 0x50, 0x44, 0x46)                       // %PDF
        private val JPG_HEADER = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private val PNG_HEADER = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

        fun detect(bytes: ByteArray): DocumentType? = when {
            bytes.startsWith(PDF_HEADER) -> PDF
            bytes.startsWith(JPG_HEADER) -> JPG
            bytes.startsWith(PNG_HEADER) -> PNG
            else -> null
        }

        private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
            size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
    }
}

/** minSdk 24'te InputStream.readNBytes yok: en fazla [limit] bayt okur. */
internal fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
