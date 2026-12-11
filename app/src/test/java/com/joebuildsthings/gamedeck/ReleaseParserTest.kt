package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.update.ReleaseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseParserTest {

    private fun release(
        tag: String = "\"tag_name\": \"v0.8.0\"",
        url: String = "\"html_url\": \"https://github.com/JoeBuildsThings/gamedeck/releases/tag/v0.8.0\"",
        extra: String = "",
        assets: String = "\"assets\": [{\"name\": \"app-release.apk\", \"browser_download_url\": \"https://example.com/app-release.apk\"}]"
    ) = "{ $tag, $url, \"body\": \"Notes here\", $assets $extra }"

    @Test fun validWithApkAsset() {
        val info = ReleaseParser.parse(release())
        assertNotNull(info)
        assertEquals("v0.8.0", info!!.tag)
        assertEquals("https://github.com/JoeBuildsThings/gamedeck/releases/tag/v0.8.0", info.pageUrl)
        assertEquals("https://example.com/app-release.apk", info.apkUrl)
        assertEquals("Notes here", info.notes)
    }

    @Test fun noApkAssetGivesNullApkUrl() {
        val info = ReleaseParser.parse(release(assets = "\"assets\": [{\"name\": \"notes.txt\", \"browser_download_url\": \"https://example.com/notes.txt\"}]"))
        assertNotNull(info)
        assertNull(info!!.apkUrl)
    }

    @Test fun missingAssetsGivesNullApkUrl() {
        val info = ReleaseParser.parse("{\"tag_name\": \"v0.8.0\", \"html_url\": \"https://x.test/r\"}")
        assertNotNull(info)
        assertNull(info!!.apkUrl)
        assertEquals("", info.notes)
    }

    @Test fun draftIsNull() = assertNull(ReleaseParser.parse(release(extra = ", \"draft\": true")))

    @Test fun prereleaseIsNull() = assertNull(ReleaseParser.parse(release(extra = ", \"prerelease\": true")))

    @Test fun falseFlagsStillParse() = assertNotNull(ReleaseParser.parse(release(extra = ", \"draft\": false, \"prerelease\": false")))

    @Test fun malformedIsNull() {
        assertNull(ReleaseParser.parse("not json"))
        assertNull(ReleaseParser.parse(""))
        assertNull(ReleaseParser.parse("[1, 2"))
    }

    @Test fun missingTagIsNull() = assertNull(ReleaseParser.parse(release(tag = "\"name\": \"x\"")))

    @Test fun missingPageUrlIsNull() = assertNull(ReleaseParser.parse(release(url = "\"name\": \"x\"")))
}
