package com.harputoglu.orhun.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastHttpTest {

    @Test
    fun noHeaderMeansFull() {
        assertEquals(CastRange.Full, CastHttp.parseRange(null, 100))
        assertEquals(CastRange.Full, CastHttp.parseRange("", 100))
        assertEquals(CastRange.Full, CastHttp.parseRange("items=0-5", 100))
        assertEquals(CastRange.Full, CastHttp.parseRange("bytes=0-1,4-5", 100))
    }

    @Test
    fun openEndedAndClampedRanges() {
        assertEquals(CastRange.Partial(0, 99), CastHttp.parseRange("bytes=0-", 100))
        assertEquals(CastRange.Partial(40, 99), CastHttp.parseRange("bytes=40-", 100))
        assertEquals(CastRange.Partial(10, 20), CastHttp.parseRange("bytes=10-20", 100))
        assertEquals(CastRange.Partial(10, 99), CastHttp.parseRange("bytes=10-500", 100))
        assertEquals(CastRange.Partial(0, 0), CastHttp.parseRange("bytes=0-0", 1))
    }

    @Test
    fun suffixRanges() {
        assertEquals(CastRange.Partial(90, 99), CastHttp.parseRange("bytes=-10", 100))
        assertEquals(CastRange.Partial(0, 99), CastHttp.parseRange("bytes=-500", 100))
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=-0", 100))
    }

    @Test
    fun invalidOrUnsatisfiableRanges() {
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=-", 100))
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=100-", 100))
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=200-300", 100))
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=20-10", 100))
        assertEquals(CastRange.Unsatisfiable, CastHttp.parseRange("bytes=0-1", 0))
        assertEquals(CastRange.Full, CastHttp.parseRange("bytes=abc-def", 100))
        assertEquals(CastRange.Full, CastHttp.parseRange("bytes=0-5", -1))
    }

    @Test
    fun contentRangeFormat() {
        assertEquals("bytes 90-99/100", CastHttp.contentRange(90, 99, 100))
    }

    @Test
    fun mediaKindsAndMimeInference() {
        assertEquals(CastMediaKind.VIDEO, CastMediaKind.fromMime("video/mp4"))
        assertEquals(CastMediaKind.AUDIO, CastMediaKind.fromMime("audio/mpeg; charset=utf-8"))
        assertEquals(CastMediaKind.IMAGE, CastMediaKind.fromMime("IMAGE/JPEG"))
        assertNull(CastMediaKind.fromMime("application/pdf"))

        assertEquals("video/mp4", CastMediaTypes.inferMime("https://example.com/video.mp4?token=1"))
        assertEquals("audio/mpeg", CastMediaTypes.inferMime("chanson.MP3"))
        assertEquals("image/webp", CastMediaTypes.inferMime("photo.webp#x"))
        assertNull(CastMediaTypes.inferMime("https://example.com/stream"))
        assertNull(CastMediaTypes.inferMime(null))
        assertTrue(CastMediaTypes.displayName("Photo.jpg", "image/jpeg") == "Photo.jpg")
    }
}
