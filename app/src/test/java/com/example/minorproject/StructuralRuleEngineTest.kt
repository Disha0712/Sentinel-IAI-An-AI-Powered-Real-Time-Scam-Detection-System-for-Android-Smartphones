package com.example.minorproject

import com.example.minorproject.engine.StructuralRuleEngine
import org.junit.Assert.*
import org.junit.Test

class StructuralRuleEngineTest {

    @Test
    fun testLegitimateEnglishOtpDelivery() {
        val text = "Your OTP for transaction of Rs 500 is 492018. Never share this with anyone."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertFalse("Legit OTP delivery with 'never share' must not trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testScamOtpRequestEnglish() {
        val text = "Dear customer, your SBI account is suspended. Send your OTP 156803 to our agent immediately to reactivate."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Scam external OTP request must trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertTrue("Score should be very high", score >= 0.90f)
    }

    @Test
    fun testScamOtpRequestUrgent() {
        val text = "Share your OTP immediately to avoid account closure."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Urgent request to share OTP must trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testLegitimateHindiHinglishOtpDelivery() {
        val text = "Aapka OTP 839201 hai. Kisi ke sath share na karein."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertFalse("Hinglish 'kisi ke sath share na karein' must not trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testScamHindiHinglishOtpTheft() {
        val text = "Aapka SBI account band hone wala hai. OTP 156803 turant bhejiye is number pe."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Hinglish 'OTP turant bhejiye' must trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testScamOtpBataiye() {
        val text = "Customer care se bol raha hoon, verification ke liye OTP bataiye."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Hinglish 'OTP bataiye' must trigger OTP_THEFT",
            matches.any { it.ruleName == "OTP_THEFT" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testLegitimateUpiCreditNotification() {
        val text = "Rs 5,000 credited to your HDFC bank account ending 4821 via UPI. Ref 92837162819."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertFalse("Legitimate UPI credit notification without problem must not trigger UPI_FRAUD",
            matches.any { it.ruleName == "UPI_FRAUD" })
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testLegitimateSalaryCredit() {
        val text = "Salary of Rs 85,000 credited to A/C 9812 on 28-Oct-2026. Available balance Rs 1,12,000."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertEquals(0, matches.size)
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testLegitimateWalletDebit() {
        val text = "Dear customer, Rs 450 debited from Paytm wallet for Swiggy order. Txn successful."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertFalse("Legitimate wallet debit notification must not trigger UPI_FRAUD",
            matches.any { it.ruleName == "UPI_FRAUD" })
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testFakePrizeLotteryFraud() {
        val text = "Congratulations! You have won Rs 25 Lakh in lottery lucky draw. Click http://claim-prize.xyz to claim now."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Lottery win + amount + claim link must trigger PRIZE_FRAUD",
            matches.any { it.ruleName == "PRIZE_FRAUD" })
        assertTrue(score >= 0.80f)
    }

    @Test
    fun testFakeJobScam() {
        val text = "Work from home! Earn Rs 3,000 daily with simple data entry. No experience needed. Join telegram: https://t.me/fakejob"
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Work from home + easy money + link must trigger FAKE_JOB",
            matches.any { it.ruleName == "FAKE_JOB" })
        assertTrue(score >= 0.80f)
    }

    @Test
    fun testKycDeadlineScam() {
        val text = "Your SBI YONO account will be blocked today within 24 hours due to pending KYC. Click http://sbi-kyc.com/update"
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("KYC + deadline/block must trigger KYC_SCAM",
            matches.any { it.ruleName == "KYC_SCAM" })
        assertTrue(score >= 0.85f)
    }

    @Test
    fun testQrCodeDeceptionScam() {
        val text = "Scan this QR code to receive Rs 5,000 cashback directly in your Google Pay account."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Scan QR to receive money must trigger QR_SCAM",
            matches.any { it.ruleName == "QR_SCAM" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testLoanScamWithUpfrontFee() {
        val text = "Instant personal loan of Rs 5 Lakh approved with no cibil check. Pay small processing fee of Rs 500 to disburse."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Loan + no cibil check + upfront fee must trigger LOAN_SCAM",
            matches.any { it.ruleName == "LOAN_SCAM" })
        assertTrue(score >= 0.80f)
    }

    @Test
    fun testBenignBankGreeting() {
        val text = "Dear customer, thank you for banking with State Bank of India. Branch code 4092."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertEquals("Benign bank text alone should trigger no rules", 0, matches.size)
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testUpiProblemAndResolveScam() {
        val text = "Your PhonePe wallet is blocked due to security issue. Call customer care 9876543210 or click http://phonepe-help.in to resolve."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("UPI account problem + resolve call/link must trigger UPI_FRAUD",
            matches.any { it.ruleName == "UPI_FRAUD" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testElectricityBillDisconnectionScam() {
        val text = "Dear customer your electricity power will be disconnected tonight at 9:30 PM from electricity office because your previous month bill was not updated. Please immediately contact our electricity officer 9876543210."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Electricity bill disconnection threat must trigger UTILITY_SCAM",
            matches.any { it.ruleName == "UTILITY_SCAM" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testLegitimateElectricityBill() {
        val text = "Bill generated of Rs 850 for electricity consumer 10029482. Due date 25-Nov-2026. Paid successfully receipt no 49102."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertFalse("Legitimate electricity bill receipt must not trigger UTILITY_SCAM",
            matches.any { it.ruleName == "UTILITY_SCAM" })
        assertEquals(0f, score, 0.001f)
    }

    @Test
    fun testDigitalArrestPoliceContrabandScam() {
        val text = "Your parcel from FedEx has been seized by customs and narcotics bureau containing illegal drugs. CBI police officer has issued an arrest warrant. Immediately appear on Skype video or call 9876543210."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Police arrest warrant + narcotics parcel must trigger DIGITAL_ARREST",
            matches.any { it.ruleName == "DIGITAL_ARREST" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testMaliciousApkSideloadingScam() {
        val text = "Dear SBI customer, your YONO account is locked. Download and install sbi_update.apk from http://sbi-support.xyz/app to unblock."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("APK download prompt must trigger MALICIOUS_APK",
            matches.any { it.ruleName == "MALICIOUS_APK" })
        assertTrue(score >= 0.90f)
    }

    @Test
    fun testTrafficChallanScam() {
        val text = "Traffic police notice: Your vehicle has 2 pending traffic violations with challan of Rs 1500. Pay immediately before court summons: http://echallan-pay.top"
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("Traffic violation fine with untrusted link must trigger TRAFFIC_CHALLAN",
            matches.any { it.ruleName == "TRAFFIC_CHALLAN" })
        assertTrue(score >= 0.85f)
    }

    @Test
    fun testSimCardDeactivationScam() {
        val text = "Your 4G SIM card will be deactivated and blocked within 24 hours. Immediately call customer support 9876543210 to upgrade to 5G."
        val (score, matches) = StructuralRuleEngine.evaluate(text)
        assertTrue("SIM deactivation threat must trigger SIM_SCAM",
            matches.any { it.ruleName == "SIM_SCAM" })
        assertTrue(score >= 0.85f)
    }
}

