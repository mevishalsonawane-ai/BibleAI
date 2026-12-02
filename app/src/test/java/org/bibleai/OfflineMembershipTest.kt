package org.bibleai

import java.security.KeyPairGenerator
import org.junit.Assert.*
import org.junit.Test
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter

class OfflineMembershipTest {
    private fun device() = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val admin = device()
    private val applicant = device()
    private val invite = OfflineMembership(admin, emptyList()).create("Choir")
    private val request = OfflineMembership(applicant, emptyList()).request(invite, "Mary")
    private val events = listOf(invite, request)

    @Test fun approvalAndRejectionBothRequireAdminAndMatchingRequest() {
        for (approve in listOf(true, false)) {
            val decision = OfflineMembership(admin, events).decide(request, approve)
            OfflineMembership(applicant, events).acceptDecision(MembershipCode.parse(decision.wire))
            assertThrows(IllegalArgumentException::class.java) { OfflineMembership(device(), events).acceptDecision(decision) }
            assertThrows(IllegalArgumentException::class.java) { OfflineMembership(applicant, events).decide(request, true) }
            assertThrows(IllegalArgumentException::class.java) { OfflineMembership(admin, events + decision).decide(request, !approve) }
        }
    }
    @Test fun forgedDecisionAndDifferentApplicationAreRejected() {
        val forged = MembershipCode.issue(MembershipKind.APPROVE, invite.group, request.id, device())
        assertThrows(IllegalArgumentException::class.java) { OfflineMembership(applicant, events).acceptDecision(forged) }
        val another = OfflineMembership(applicant, emptyList()).request(invite, "Mary")
        val decision = OfflineMembership(admin, events).decide(request, true)
        assertThrows(IllegalArgumentException::class.java) { OfflineMembership(applicant, listOf(invite, another)).acceptDecision(decision) }
        assertThrows(IllegalArgumentException::class.java) { MembershipCode.parse(decision.wire.replace("APPROVE", "REJECT")) }
    }
    @Test fun qrEncodesAndDecodesAllStepsOffline() {
        val decision = OfflineMembership(admin, events).decide(request, true)
        for (event in events + decision) {
            val matrix = QRCodeWriter().encode(event.wire, BarcodeFormat.QR_CODE, 600, 600)
            val pixels = IntArray(600 * 600) { if (matrix[it % 600, it / 600]) -16777216 else -1 }
            val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(600, 600, pixels)))
            assertEquals(event.id, MembershipCode.parse(QRCodeReader().decode(image).text).id)
        }
    }
}
