package com.trucdecomptable.cadran

import com.trucdecomptable.cadran.update.UpdateChecker
import com.trucdecomptable.cadran.update.UpdateSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test fun versionPlusRecente() {
        assertTrue(UpdateChecker.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(UpdateChecker.compareVersions("1.0.0", "1.0.1") < 0)
        assertEquals(0, UpdateChecker.compareVersions("1.2.0", "1.2"))
    }

    @Test fun extraitLaVersion() {
        assertEquals("1.2.3", UpdateChecker.extractVersion("Cadran v1.2.3"))
        assertNull(UpdateChecker.extractVersion("latest"))
    }

    @Test fun manifesteAnnonceUneMiseAJour() {
        val body = """{"version":"1.0.1","notes":"Build","apk":"https://x/app-release.apk","sha256":"AB"}"""
        val r = UpdateChecker.parseManifest(body, "1.0.0")
        assertTrue(r is UpdateChecker.CheckResult.Available)
        val info = (r as UpdateChecker.CheckResult.Available).info
        assertEquals("1.0.1", info.version)
        assertEquals("ab", info.sha256)
    }

    @Test fun manifesteDejaAJour() {
        val body = """{"version":"1.0.0","apk":"https://x/app-release.apk"}"""
        assertTrue(UpdateChecker.parseManifest(body, "1.0.0") is UpdateChecker.CheckResult.UpToDate)
    }

    @Test fun manifesteIllisible() {
        assertNull(UpdateChecker.parseManifest("pas du json", "1.0.0"))
        assertNull(UpdateChecker.parseManifest("{}", "1.0.0"))
    }

    @Test fun apiIgnoreLesBrouillons() {
        val body = """[
            {"draft":true,"tag_name":"v9.9.9","assets":[{"name":"app-release.apk","browser_download_url":"https://x/9.apk"}]},
            {"draft":false,"tag_name":"latest","name":"Cadran v1.0.2","assets":[{"name":"app-release.apk","browser_download_url":"https://x/2.apk"}]}
        ]"""
        val r = UpdateChecker.parseApi(body, "1.0.0")
        assertTrue(r is UpdateChecker.CheckResult.Available)
        assertEquals("1.0.2", (r as UpdateChecker.CheckResult.Available).info.version)
    }

    @Test fun apiSansApkEstIgnoree() {
        val body = """[{"draft":false,"tag_name":"v1.2.0","assets":[{"name":"notes.txt"}]}]"""
        assertTrue(UpdateChecker.parseApi(body, "1.0.0") is UpdateChecker.CheckResult.UpToDate)
    }

    @Test fun plancherHoraire() {
        val now = 10_000_000L
        assertTrue(UpdateSchedule.isDue(manual = true, lastCheckAt = now, now = now))
        assertTrue(UpdateSchedule.isDue(manual = false, lastCheckAt = UpdateSchedule.NEVER, now = now))
        assertFalse(UpdateSchedule.isDue(manual = false, lastCheckAt = now - 30 * 60_000L, now = now))
        assertTrue(UpdateSchedule.isDue(manual = false, lastCheckAt = now - 61 * 60_000L, now = now))
    }

    @Test fun raisonHttpLisible() {
        assertNotNull(UpdateChecker.httpReason(403, "0"))
        assertEquals("ressource absente (HTTP 404)", UpdateChecker.httpReason(404, "5"))
    }
}
