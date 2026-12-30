package nl.xiro.xplorerv.net

/**
 * Camera command helpers. SD format accepts Status only from Cmd 3010.
 */
object NovatekClient {
    fun formatStatus(xml: String?): Int? = SdFormat.parseStatus(xml)

    fun formatSucceeded(xml: String?): Boolean = SdFormat.succeeded(formatStatus(xml))
}
