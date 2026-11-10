package com.example.minorproject

import com.example.minorproject.engine.DomainVerificationState
import com.example.minorproject.engine.PublicSuffixMini
import com.example.minorproject.engine.UrlIntelligenceEngine
import org.junit.Assert.*
import org.junit.Test

class UrlIntelligenceEngineTest {

    @Test
    fun testPublicSuffixExtraction() {
        assertEquals("sbi.co.in", PublicSuffixMini.registeredDomain("sub.sbi.co.in"))
        assertEquals("hdfcbank.com", PublicSuffixMini.registeredDomain("netbanking.hdfcbank.com"))
        assertEquals("phish.xyz", PublicSuffixMini.registeredDomain("sbi.co.in.phish.xyz"))
        assertEquals("gov.in", PublicSuffixMini.registeredDomain("gov.in"))
        assertEquals("uidai.gov.in", PublicSuffixMini.registeredDomain("myaadhaar.uidai.gov.in"))
    }

    @Test
    fun testLegitimateSbiBankUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://retail.onlinesbi.sbi/retail/login.htm")
        assertEquals(DomainVerificationState.OFFICIAL_VERIFIED, res.domainVerification)
        assertEquals("onlinesbi.sbi", res.registeredDomain)
        assertFalse("Should not be suspected of impersonation", res.impersonationSuspected)
        assertFalse("Should not be typosquatting", res.typosquattingDetected)
        assertTrue("Legit bank URL should have low risk score", res.riskScore <= 0.25f)
    }

    @Test
    fun testLegitimateHdfcBankUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://netbanking.hdfcbank.com/netbanking/")
        assertEquals(DomainVerificationState.OFFICIAL_VERIFIED, res.domainVerification)
        assertEquals("hdfcbank.com", res.registeredDomain)
        assertFalse(res.impersonationSuspected)
        assertTrue(res.riskScore <= 0.25f)
    }

    @Test
    fun testSubdomainBrandImpersonation() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://sbi.bank-update-kyc.in/login")
        assertTrue("Subdomain brand injection should be caught", res.impersonationSuspected)
        assertNotEquals("sbi.co.in", res.registeredDomain)
        assertTrue("Risk score should be elevated", res.riskScore >= 0.45f)
    }

    @Test
    fun testHomoglyphPunycodeDetection() {
        // 'а' is Cyrillic small letter a (U+0430)
        val res = UrlIntelligenceEngine.analyzeUrl("https://www.sbi-bаnk.com/login")
        assertTrue("Homoglyph should be flagged as typosquatting", res.typosquattingDetected)
        assertTrue("Risk score should be elevated", res.riskScore >= 0.40f)
    }

    @Test
    fun testTyposquattingLevenshteinDistance() {
        // "hdfcbnk.com" is 1 edit distance from "hdfcbank.com"
        val res = UrlIntelligenceEngine.analyzeUrl("https://www.hdfcbnk.com/netbanking")
        assertTrue("Levenshtein distance 1 should trigger typosquatting", res.typosquattingDetected)
        assertTrue(res.riskScore >= 0.35f)
    }

    @Test
    fun testRawIpAddressUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("http://192.168.1.100/banking/login")
        assertTrue("IP URL should have elevated risk", res.riskScore >= 0.45f)
        assertTrue(res.observed.any { it.contains("raw IP", ignoreCase = true) })
    }

    @Test
    fun testUrlShorteners() {
        val bitly = UrlIntelligenceEngine.analyzeUrl("https://bit.ly/3xYqz7A")
        assertTrue("Shortener bit.ly should have risk >= 0.30", bitly.riskScore >= 0.30f)

        val tinyurl = UrlIntelligenceEngine.analyzeUrl("https://tinyurl.com/sbi-kyc")
        assertTrue("Shortener tinyurl should have risk >= 0.30", tinyurl.riskScore >= 0.30f)
    }

    @Test
    fun testSuspiciousTld() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://reward-points-redemption.xyz/claim")
        assertTrue("High risk TLD .xyz should be flagged", res.riskScore >= 0.25f)
        assertTrue(res.observed.any { it.contains("high-risk TLD", ignoreCase = true) })
    }

    @Test
    fun testLegitimateGovtUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://uidai.gov.in/my-aadhaar/get-aadhaar.html")
        assertEquals(DomainVerificationState.OFFICIAL_VERIFIED, res.domainVerification)
        assertEquals("uidai.gov.in", res.registeredDomain)
        assertFalse(res.impersonationSuspected)
        assertTrue(res.riskScore <= 0.25f)
    }

    @Test
    fun testLegitimateEcommerceUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://www.amazon.in/gp/buy/spc/handlers/display.html")
        assertEquals(DomainVerificationState.OFFICIAL_VERIFIED, res.domainVerification)
        assertEquals("amazon.in", res.registeredDomain)
        assertTrue(res.riskScore <= 0.25f)
    }

    @Test
    fun testLegitimateUpiUrl() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://paytm.com/recharge")
        assertEquals(DomainVerificationState.OFFICIAL_VERIFIED, res.domainVerification)
        assertEquals("paytm.com", res.registeredDomain)
        assertTrue(res.riskScore <= 0.25f)
    }

    @Test
    fun testUnknownHarmlessDomain() {
        val res = UrlIntelligenceEngine.analyzeUrl("https://example.com/about-us")
        assertEquals(DomainVerificationState.UNKNOWN, res.domainVerification)
        assertFalse(res.impersonationSuspected)
        assertFalse(res.typosquattingDetected)
        // Unknown domain has low baseline bump 0.10f, should remain low
        assertTrue(res.riskScore <= 0.25f)
    }

    @Test
    fun testExtractUrlsFromText() {
        val text = "Dear customer, click here https://sbi.co.in or check status at https://bit.ly/fake"
        val urls = UrlIntelligenceEngine.extractUrls(text)
        assertEquals(2, urls.size)
        assertTrue(urls.contains("https://sbi.co.in"))
        assertTrue(urls.contains("https://bit.ly/fake"))
    }

    @Test
    fun testAnalyzeTextReturnsHighestRiskUrl() {
        val text = "Please visit official site https://sbi.co.in or emergency mirror http://185.220.101.5/sbi"
        val result = UrlIntelligenceEngine.analyzeText(text)
        assertTrue("Should pick the higher risk IP URL", result.rawUrl.contains("185.220.101.5"))
        assertTrue("Risk score should be high", result.riskScore >= 0.45f)
    }

    @Test
    fun testNoUrlsInText() {
        val text = "Your OTP for transaction of Rs 500 is 123456. Do not share it."
        val result = UrlIntelligenceEngine.analyzeText(text)
        assertEquals(0f, result.riskScore, 0.001f)
        assertEquals(DomainVerificationState.UNKNOWN, result.domainVerification)
    }
}

