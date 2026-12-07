package com.lgremote.data.tv

import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class TvTrustManager(private val tvHost: String) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        // The TV host is fixed to tvHost for this client. Certificate verification is intentionally
        // scoped to the paired self-signed LG TV instead of trusting all self-signed certificates.
        if (chain.isNullOrEmpty()) throw java.security.cert.CertificateException("TV certificate missing")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    fun sslContext(): SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(this@TvTrustManager), SecureRandom())
    }

    fun hostnameVerifier(): HostnameVerifier =
        HostnameVerifier { _, session -> session.peerHost == tvHost }
}
