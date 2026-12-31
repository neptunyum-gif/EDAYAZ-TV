package com.edayaz.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class XmlTvParserTest {
    @Test
    fun parsesProgrammeAndDescription() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <programme start="20261231180000 +0300" stop="20261231190000 +0300" channel="trt1">
                <title lang="tr">Ana Haber</title>
                <desc>Günün gelişmeleri</desc>
              </programme>
            </tv>"""
        val result = XmlTvParser.parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(1, result.size)
        assertEquals("trt1", result[0].channelId)
        assertEquals("Ana Haber", result[0].title)
        assertEquals("Günün gelişmeleri", result[0].description)
        assertEquals(60 * 60 * 1000L, result[0].stopMillis - result[0].startMillis)
    }

    @Test
    fun skipsMalformedOrIncompleteProgramme() {
        val xml = """<tv>
            <programme channel="x" start="bad" stop="bad"><title>Eksik</title></programme>
            <programme channel="y" start="20261231180000 +0000" stop="20261231170000 +0000"><title>Ters saat</title></programme>
            </tv>"""
        assertTrue(XmlTvParser.parse(ByteArrayInputStream(xml.toByteArray())).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLimit() {
        XmlTvParser.parse(ByteArrayInputStream("<tv/>".toByteArray()), 0)
    }
}
