package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovatekXmlParserTest {
    @Test
    fun parsesStandardAllFileList() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <LIST>
              <ALLFile>
                <File>
                  <NAME>FILE0001.JPG</NAME>
                  <FPATH>A:\DCIM\PHOTO\FILE0001.JPG</FPATH>
                  <SIZE>12345</SIZE>
                  <TIME>2024/01/02 03:04:05</TIME>
                  <ATTR>32</ATTR>
                </File>
              </ALLFile>
              <ALLFile>
                <File>
                  <NAME>FILE0002.MOV</NAME>
                  <FPATH>A:\DCIM\MOVIE\FILE0002.MOV</FPATH>
                  <SIZE>999</SIZE>
                  <TIME>2024/01/02 03:05:00</TIME>
                </File>
              </ALLFile>
            </LIST>
        """.trimIndent()
        val result = NovatekXmlParser.parse(xml)
        assertTrue(result.wellFormedXml)
        assertEquals(2, result.files.size)
        assertEquals("FILE0001.JPG", result.files[0].name)
        assertEquals("A:\\DCIM\\PHOTO\\FILE0001.JPG", result.files[0].fpath)
        assertEquals("12345", result.files[0].size)
        assertEquals("FILE0002.MOV", result.files[1].name)
    }

    @Test
    fun parsesFunctionCmdStatusAndString() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <Function>
              <Cmd>3012</Cmd>
              <Status>0</Status>
              <String>XIRO-FW-TEST</String>
            </Function>
        """.trimIndent()
        val result = NovatekXmlParser.parse(xml)
        assertTrue(result.wellFormedXml)
        assertEquals(1, result.commands.size)
        assertEquals("3012", result.commands[0].cmd)
        assertEquals("0", result.commands[0].status)
        assertEquals("XIRO-FW-TEST", result.commands[0].stringValue)
    }

    @Test
    fun parsesRepeatedCmdStatusPairsFrom3014() {
        val xml = """
            <Function>
              <Cmd>1002</Cmd>
              <Status>1</Status>
              <Cmd>2016</Cmd>
              <Status>0</Status>
            </Function>
        """.trimIndent()
        val result = NovatekXmlParser.parse(xml)
        assertEquals(2, result.commands.size)
        assertEquals("1002", result.commands[0].cmd)
        assertEquals("1", result.commands[0].status)
        assertEquals("2016", result.commands[1].cmd)
        assertEquals("0", result.commands[1].status)
    }

    @Test
    fun emptyAndMalformedDoNotCrash() {
        val empty = NovatekXmlParser.parse("   ")
        assertTrue(empty.looksEmpty)
        assertNotNull(empty.parseNote)

        val malformed = NovatekXmlParser.parse("<Function><Cmd>3014</Cmd><Status>0</Status>")
        assertFalse(malformed.wellFormedXml)
        assertEquals("3014", malformed.commands.first().cmd)
        assertEquals("0", malformed.commands.first().status)
    }

    @Test
    fun unknownXmlFallsBackGracefully() {
        val xml = "<WeirdRoot><Hello>world</Hello></WeirdRoot>"
        val result = NovatekXmlParser.parse(xml)
        assertTrue(result.wellFormedXml)
        assertTrue(result.looksEmpty)
        assertEquals("WeirdRoot", result.rootTag)
        assertNotNull(result.parseNote)
    }

    @Test
    fun unknownFileTagsArePreservedAsExtras() {
        val xml = """
            <LIST>
              <ALLFile>
                <File>
                  <NAME>A.JPG</NAME>
                  <FPATH>A:\PHOTO\A.JPG</FPATH>
                  <CUSTOMTAG>xyz</CUSTOMTAG>
                </File>
              </ALLFile>
            </LIST>
        """.trimIndent()
        val result = NovatekXmlParser.parse(xml)
        assertEquals(1, result.files.size)
        assertEquals("xyz", result.files[0].extraTags["CUSTOMTAG"])
    }
}
