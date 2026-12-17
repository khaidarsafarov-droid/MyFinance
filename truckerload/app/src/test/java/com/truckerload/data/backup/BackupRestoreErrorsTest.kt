package com.truckerload.data.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRestoreErrorsTest {

    @Test
    fun pathsAndExceptionNamesAreHiddenFromDrivers() {
        assertTrue(BackupRestoreErrors.isTechnical("/data/user/0/com.truckerload/files/x.zip: open failed: ENOENT"))
        assertTrue(BackupRestoreErrors.isTechnical("C:\\backups\\a.zip"))
        assertTrue(BackupRestoreErrors.isTechnical("java.io.IOException: broken pipe"))
        assertTrue(BackupRestoreErrors.isTechnical("sqlite_full (code 13)"))
    }

    @Test
    fun plainSentencesStayVisible() {
        assertFalse(BackupRestoreErrors.isTechnical("No space left on device"))
    }
}
