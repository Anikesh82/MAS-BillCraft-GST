package com.example

import com.example.data.Invoice
import com.example.domain.ClientDisplayFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientDisplayFormatterTest {

    @Test
    fun omitsShippingAddressWhenIdenticalToRegisteredIgnoringCaseAndPunctuation() {
        val invoice = Invoice(
            customerName = "Apex Traders Pvt Ltd",
            customerRegisteredAddress = "Plot 12, MIDC Phase II,\nPune - 411019",
            customerShippingAddress = "plot 12 midc phase ii pune 411019"
        )

        val formatted = ClientDisplayFormatter.format(invoice)
        assertEquals("Apex Traders Pvt Ltd", formatted.displayName)
        assertEquals("Plot 12, MIDC Phase II, Pune - 411019", formatted.registeredAddress)
        assertNull(formatted.distinctShippingAddress)
        assertTrue(
            ClientDisplayFormatter.addressesMatch(
                invoice.customerRegisteredAddress,
                invoice.customerShippingAddress
            )
        )
    }

    @Test
    fun preservesDistinctShippingAddress() {
        val invoice = Invoice(
            customerName = "Apex Traders Pvt Ltd",
            customerRegisteredAddress = "Plot 12, MIDC, Pune 411019",
            customerShippingAddress = "Warehouse 9, Bhiwandi, Thane 421302"
        )

        val formatted = ClientDisplayFormatter.format(invoice)
        assertEquals("Plot 12, MIDC, Pune 411019", formatted.registeredAddress)
        assertEquals("Warehouse 9, Bhiwandi, Thane 421302", formatted.distinctShippingAddress)
        assertFalse(
            ClientDisplayFormatter.addressesMatch(
                invoice.customerRegisteredAddress,
                invoice.customerShippingAddress
            )
        )
    }

    @Test
    fun stripsAccidentalLabelPrefixesAndRepeatedClientNameInAddresses() {
        val invoice = Invoice(
            customerName = "Account Name - Sunrise Interiors",
            customerRegisteredAddress = "Registered Address – Sunrise Interiors\nShop 4, MG Road, Bengaluru 560001",
            customerShippingAddress = "Shipping Address: Sunrise Interiors, Shop 4, MG Road, Bengaluru 560001",
            customerPan = "PAN - ABCDE1234F",
            customerGst = "GSTIN: 29ABCDE1234F1Z5"
        )

        val formatted = ClientDisplayFormatter.format(invoice)
        assertEquals("Sunrise Interiors", formatted.displayName)
        assertEquals("Shop 4, MG Road, Bengaluru 560001", formatted.registeredAddress)
        assertNull(formatted.distinctShippingAddress)
        assertEquals("ABCDE1234F", formatted.pan)
        assertEquals("29ABCDE1234F1Z5", formatted.gst)
    }

    @Test
    fun doesNotStripStreetNameStartingWithClientWordWithoutDelimiter() {
        val invoice = Invoice(
            customerName = "Metro",
            customerRegisteredAddress = "Metro Station Road, Block B, Delhi 110001",
            customerShippingAddress = ""
        )

        val formatted = ClientDisplayFormatter.format(invoice)
        assertEquals("Metro", formatted.displayName)
        assertEquals("Metro Station Road, Block B, Delhi 110001", formatted.registeredAddress)
        assertNull(formatted.distinctShippingAddress)
    }

    @Test
    fun blankAddressesNeverMatchAndReturnEmptyOrNull() {
        assertFalse(ClientDisplayFormatter.addressesMatch("", ""))
        assertFalse(ClientDisplayFormatter.addressesMatch("123 Main St", ""))
        assertNull(ClientDisplayFormatter.distinctShippingAddress("123 Main St", "   ", "Acme"))
    }
}
