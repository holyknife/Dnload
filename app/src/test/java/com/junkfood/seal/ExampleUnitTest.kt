package com.junkfood.seal

import com.junkfood.seal.util.DnloadErrorClassifier
import com.junkfood.seal.util.DnloadErrorKind
import com.junkfood.seal.util.FilenameSanitizer
import com.junkfood.seal.util.Format
import com.junkfood.seal.util.StreamCatalogBuilder
import com.junkfood.seal.util.UrlValidationResult
import com.junkfood.seal.util.UrlValidator
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.YtdlpStageParser
import com.junkfood.seal.util.connectWithDelimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun testTextJoin() {
        assertEquals(
            connectWithDelimiter("123", "456", "789", delimiter = ","),
            listOf(123, 456, 789).joinToString(separator = ",") { it.toString() },
        )
        assertEquals(connectWithDelimiter(delimiter = ","), "")
    }

    @Test
    fun testUrlValidatorPreservesParametersAndDetectsMultiples() {
        val singleRes =
            UrlValidator.validateInput(
                "  Check this out: https://www.youtube.com/watch?v=abc123XYZ&t=42s&list=PL999  "
            )
        assertTrue(singleRes is UrlValidationResult.Valid)
        assertEquals(
            "https://www.youtube.com/watch?v=abc123XYZ&t=42s&list=PL999",
            (singleRes as UrlValidationResult.Valid).url,
        )

        val multiRes =
            UrlValidator.validateInput(
                "https://youtu.be/first111 and https://vimeo.com/222222"
            )
        assertTrue(multiRes is UrlValidationResult.MultipleUrls)

        val emptyRes = UrlValidator.validateInput("   ")
        assertTrue(emptyRes is UrlValidationResult.Empty)

        val invalidRes = UrlValidator.validateInput("not a valid link")
        assertTrue(invalidRes is UrlValidationResult.Invalid)
    }

    @Test
    fun testFilenameSanitizerNepaliAndUnicodeSupport() {
        val nepaliInput = "नेपाली गीत: भाग १ / २ * विशेष?.mp4"
        val sanitized =
            FilenameSanitizer.sanitizeBaseName(
                customInput = nepaliInput,
                fallbackTitle = "Fallback",
                targetExtension = "mp4",
            )
        assertTrue(sanitized.contains("नेपाली गीत"))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains(":"))
        assertFalse(sanitized.contains("*"))
        assertFalse(sanitized.endsWith(".mp4"))
        assertFalse(sanitized.endsWith("."))
    }

    @Test
    fun testErrorClassifierDistinguishesCategories() {
        val unsupported =
            DnloadErrorClassifier.classify(
                RuntimeException("ERROR: Unsupported URL: https://example.com/foo")
            )
        assertEquals(DnloadErrorKind.UNSUPPORTED_LINK, unsupported.kind)
        assertEquals("This link is not supported.", unsupported.userMessage)

        val privateErr =
            DnloadErrorClassifier.classify(
                RuntimeException("ERROR: [youtube] This video is private. Sign in to confirm")
            )
        assertEquals(DnloadErrorKind.PRIVATE_OR_AUTH_REQUIRED, privateErr.kind)

        val deletedErr =
            DnloadErrorClassifier.classify(
                RuntimeException("ERROR: Video unavailable. This video has been removed by the uploader")
            )
        assertEquals(DnloadErrorKind.UNAVAILABLE_OR_DELETED, deletedErr.kind)

        val netErr =
            DnloadErrorClassifier.classify(
                RuntimeException("Unable to download webpage: timed out")
            )
        assertEquals(DnloadErrorKind.NETWORK_FAILURE, netErr.kind)
        assertTrue(netErr.isRetryable)
    }

    @Test
    fun testStageParserHonestStages() {
        assertEquals(
            "Downloading",
            YtdlpStageParser.parse("[download]  45.2% of 20.00MiB", 45f, false).stageLabel,
        )
        assertEquals(
            "Merging",
            YtdlpStageParser.parse("[Merger] Merging formats into \"out.mp4\"", 99f, false).stageLabel,
        )
        assertEquals(
            "Converting",
            YtdlpStageParser.parse("[ExtractAudio] Destination: out.mp3", 99f, true).stageLabel,
        )
        assertEquals(
            "Saving",
            YtdlpStageParser.parse("[Saving] Moving file to destination", 100f, false).stageLabel,
        )
    }

    @Test
    fun testStreamCatalogBuilderRealFormatsOnly() {
        val info =
            VideoInfo(
                title = "Sample Video",
                formats =
                    listOf(
                        Format(
                            formatId = "137",
                            ext = "mp4",
                            width = 1920.0,
                            height = 1080.0,
                            fps = 60.0,
                            vcodec = "avc1.64002a",
                            acodec = "none",
                            fileSize = 50_000_000.0,
                        ),
                        Format(
                            formatId = "18",
                            ext = "mp4",
                            width = 640.0,
                            height = 360.0,
                            fps = 30.0,
                            vcodec = "avc1.42001E",
                            acodec = "mp4a.40.2",
                            fileSize = 12_000_000.0,
                        ),
                        Format(
                            formatId = "140",
                            ext = "m4a",
                            vcodec = "none",
                            acodec = "mp4a.40.2",
                            abr = 128.0,
                            fileSize = 3_500_000.0,
                        ),
                    ),
            )
        val catalog = StreamCatalogBuilder.build(info)
        val mp4Qualities = catalog.videoQualitiesByContainer["mp4"].orEmpty()
        assertTrue(mp4Qualities.isNotEmpty())
        assertTrue(mp4Qualities.any { it.height == 1080 })
        assertTrue(mp4Qualities.any { it.height == 360 })
        assertTrue(catalog.audioFormats.isNotEmpty())
    }
}
