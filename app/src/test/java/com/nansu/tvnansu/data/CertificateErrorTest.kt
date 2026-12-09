package com.nansu.tvnansu.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLHandshakeException

class CertificateErrorTest {
    @Test
    fun recognisesAnUntrustedCertificate() {
        val e = SSLHandshakeException("java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.")
        assertTrue(isCertificateError(e))
        assertTrue(isCertificateError(IOException("fallo", CertPathValidatorException("x"))))
        assertTrue(isCertificateError(IOException("java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.")))
    }

    @Test
    fun otherNetworkErrorsAreNot() {
        assertFalse(isCertificateError(IOException("timeout")))
        assertFalse(isCertificateError(java.net.UnknownHostException("535991.plazaserver.com")))
    }
}
