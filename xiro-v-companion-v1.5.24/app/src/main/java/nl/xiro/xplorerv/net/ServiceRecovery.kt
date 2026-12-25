package nl.xiro.xplorerv.net

/**
 * A3: Camera HTTP, RTSP video, and UDP :6800 recover independently.
 * A hiccup in one service must not tear down a healthy sibling.
 */
enum class LinkService {
    HTTP,
    RTSP,
    UDP,
}

enum class RecoveryEvent {
    HTTP_TIMEOUT,
    RTSP_STALL,
    RTSP_FREEZE,
    UDP_STALE,
    NETWORK_EPOCH,
}

object ServiceRecovery {
    fun affected(event: RecoveryEvent): Set<LinkService> = when (event) {
        RecoveryEvent.HTTP_TIMEOUT -> setOf(LinkService.HTTP)
        RecoveryEvent.RTSP_STALL, RecoveryEvent.RTSP_FREEZE -> setOf(LinkService.RTSP)
        RecoveryEvent.UDP_STALE -> setOf(LinkService.UDP)
        RecoveryEvent.NETWORK_EPOCH -> setOf(LinkService.HTTP, LinkService.RTSP, LinkService.UDP)
    }

    fun restarts(event: RecoveryEvent, service: LinkService): Boolean = service in affected(event)

    fun siblingsStayUp(event: RecoveryEvent, failed: LinkService): Boolean {
        if (event == RecoveryEvent.NETWORK_EPOCH) return false
        return affected(event) == setOf(failed)
    }
}
