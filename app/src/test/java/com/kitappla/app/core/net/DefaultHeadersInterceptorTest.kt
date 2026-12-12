package com.kitappla.app.core.net

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DefaultHeadersInterceptorTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
        client = OkHttpClient.Builder().addInterceptor(DefaultHeadersInterceptor("Kitappla-Android/9.9")).build()
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun addsStandardHeaders() {
        server.enqueue(MockResponse().setResponseCode(200))
        client.newCall(Request.Builder().url(server.url("/api/v1/features")).build()).execute().close()
        val sent = server.takeRequest()
        assertEquals("application/json, */*;q=0.8", sent.getHeader("Accept"))
        assertEquals("tr-TR,tr;q=0.9", sent.getHeader("Accept-Language"))
        assertEquals("Kitappla-Android/9.9", sent.getHeader("User-Agent"))
    }

    @Test
    fun doesNotOverrideExplicitHeaders() {
        server.enqueue(MockResponse().setResponseCode(200))
        client.newCall(Request.Builder().url(server.url("/x")).header("Accept", "image/*").build()).execute().close()
        assertEquals("image/*", server.takeRequest().getHeader("Accept"))
    }
}
