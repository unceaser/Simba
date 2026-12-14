package com.pylypchuk.simba.update

import com.pylypchuk.simba.R
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateInstallTest {
    @get:Rule val folder = TemporaryFolder()
    private val release = Release("1.6.5.2", "v1.6.5.2", "", "", "https://example.org/Simba.apk", 1)
    private val dialog = MutableStateFlow(UpdateDialog.USER)
    private val state = MutableStateFlow<UpdateState>(UpdateState.Idle)

    private fun request(file: File = folder.newFile()) =
        UpdateState.Ready(release, file, launchInstaller = true).also { state.value = it }

    @Test fun downloadHandsOffOnceAndKeepsFileForManualRetry() {
        val first = request()
        val launches = mutableListOf<File>()
        val launch: (File) -> Unit = {
            assertEquals(UpdateDialog.NONE, dialog.value)
            assertEquals(UpdateState.Ready(release, it), state.value)
            launches.add(it)
        }
        handOffUpdate(first, state, dialog, launch)
        handOffUpdate(first, state, dialog, launch)
        assertEquals(listOf(first.file), launches)

        // Після скасування в Android повторний запит із налаштувань використовує той самий APK.
        val retry = request(first.file)
        handOffUpdate(retry, state, dialog, launch)
        assertEquals(listOf(first.file, first.file), launches)
        assertEquals(UpdateDialog.NONE, dialog.value)
    }

    @Test fun permissionPromptStaysUntilUserRequestsInstall() {
        val ready = UpdateState.Ready(release, folder.newFile())
        state.value = ready
        handOffUpdate(ready, state, dialog) { error("Unexpected launch") }
        assertEquals(UpdateDialog.USER, dialog.value)
        assertSame(ready, state.value)
    }

    @Test fun explicitInstallDismissesAnAutomaticReminder() {
        dialog.value = UpdateDialog.AUTO
        val ready = request()
        handOffUpdate(ready, state, dialog) { assertEquals(UpdateDialog.NONE, dialog.value) }
        assertEquals(UpdateDialog.NONE, dialog.value)
    }

    @Test fun cancelledRequestDoesNotLaunch() {
        val pending = request()
        state.value = pending.copy(launchInstaller = false)
        dialog.value = UpdateDialog.NONE
        handOffUpdate(pending, state, dialog) { error("Unexpected launch") }
        assertEquals(UpdateDialog.NONE, dialog.value)
    }

    @Test fun missingFileOffersDownloadAgain() {
        val pending = request(File(folder.root, "missing.apk"))
        dialog.value = UpdateDialog.NONE
        handOffUpdate(pending, state, dialog) { error("Missing APK") }
        assertEquals(UpdateState.Available(release), state.value)
        assertEquals(UpdateDialog.USER, dialog.value)
    }

    @Test fun installerFailureIsVisible() {
        handOffUpdate(request(), state, dialog) { throw IllegalStateException("No installer") }
        assertEquals(R.string.upd_err_installer, (state.value as UpdateState.Failed).error.res)
        assertEquals(UpdateDialog.USER, dialog.value)
    }
}
