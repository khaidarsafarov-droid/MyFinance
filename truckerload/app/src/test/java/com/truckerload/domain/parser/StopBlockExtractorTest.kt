package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StopBlockExtractorTest {

    @Test
    fun `receiver with the latest date is the delivery, billing address is ignored`() {
        val text = """
            SHIPPER #1:     Acme Glass             Pick Up Date:   08/02/22
            Address:        1 Main St
                            Columbus, OH 43207      Pick Up Time: 08:00
            RECEIVER #1:    Store A                Delivery Date:  08/03/22
            Address:        2 Oak St
                            Harrisburg, PA 17104
            RECEIVER #2:    Store B                Delivery Date:  08/04/22
            Address:        3 Elm St
                            Denver, PA 17517-9774
            RECEIVER #3:    Store C                Delivery Date:  08/03/22
                            Edison, NJ 08817
            Rate Details
            SUBMIT FREIGHT BILL TO:
                            Chicago, IL 60654
        """.trimIndent()
        val stops = StopBlockExtractor.extract(text)!!
        assertEquals("Columbus, OH", stops.pickup)
        assertEquals("Denver, PA", stops.delivery)
    }

    @Test
    fun `full state names and glued states are read`() {
        val text = """
            Shipper :1                     Pickup
            SAYREVILLE,New Jersey 08872    Shipper ID:1
            Consignee # 1                  Delivery
                     SOUTH PLAINFIELNJ 07080     Contact: Receiving
        """.trimIndent()
        val stops = StopBlockExtractor.extract(text)!!
        assertEquals("SAYREVILLE, NJ", stops.pickup)
        assertEquals("SOUTH PLAINFIEL, NJ", stops.delivery)
    }

    @Test
    fun `text without stop blocks gives nothing`() {
        assertNull(StopBlockExtractor.extract("Pickup: Dallas, TX 75201\nDelivery: Austin, TX 78701\nRate: $900"))
    }
}
