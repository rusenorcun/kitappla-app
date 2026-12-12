package com.kitappla.app.core.net

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Her isteğe standart başlıkları ekler: `Accept` (JSON tercih edilir, diğer türler de kabul; belge/görsel uçları 406 almaz),
 * `Accept-Language` (sunucu mesajları Türkçe) ve sürümü taşıyan `User-Agent` (sunucu günlüklerinde
 * ve ileride sürüm bazlı uyumluluk kararlarında kullanılır). İstemcinin kendi koyduğu başlığı ezmez.
 */
class DefaultHeadersInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val builder = request.newBuilder()
        if (request.header("Accept") == null) builder.header("Accept", "application/json, */*;q=0.8")
        if (request.header("Accept-Language") == null) builder.header("Accept-Language", "tr-TR,tr;q=0.9")
        if (request.header("User-Agent") == null) builder.header("User-Agent", userAgent)
        return chain.proceed(builder.build())
    }
}
