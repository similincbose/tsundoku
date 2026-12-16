package app.tsundoku.book.reader.ui.backup

import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.Params
import app.tsundoku.book.reader.analytics.Results
import app.tsundoku.book.reader.analytics.Sources
import app.tsundoku.book.reader.analytics.log
import app.tsundoku.book.reader.data.backup.BackupRepository
import app.tsundoku.book.reader.data.backup.GoogleDriveApis
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.utils.ApiErrorMapper

/** Why a Drive backup or restore ([event]), started from [source], got no access. */
fun Analytics.logDriveAccess(event: String, access: DriveAccess, source: String) {
    val result = when (access) {
        is DriveAccess.Granted -> return
        DriveAccess.Cancelled -> Results.SIGN_IN_CANCELLED
        DriveAccess.NeedsConsent -> Results.NO_CONSENT
        is DriveAccess.Unavailable -> Results.SIGN_IN_UNAVAILABLE
    }
    val unavailable = access as? DriveAccess.Unavailable
    log(event, Params.RESULT to result, Params.SOURCE to source, Params.CODE to unavailable?.code?.toString())
    unavailable?.cause?.let { recordError(Sources.DRIVE_SIGN_IN, it) }
}

/** What stopped a Drive backup or restore ([event]) once it had access. Being offline isn't a bug, so it's only counted. */
fun Analytics.logDriveError(event: String, error: Exception, source: String) {
    val kind = ApiErrorMapper.map(error)
    val result = when (error) {
        is GoogleDriveApis.DriveException -> Results.DRIVE_ERROR
        is BackupRepository.UnreadableBackupException -> Results.UNREADABLE
        else -> if (kind == BookError.UNKNOWN) Results.FAILED else Results.UNREACHABLE
    }
    log(
        event,
        Params.RESULT to result, Params.SOURCE to source,
        Params.STATUS to (error as? GoogleDriveApis.DriveException)?.status?.toString(), Params.ERROR to kind
    )
    if (result != Results.UNREACHABLE) recordError(Sources.BACKUP, error)
}
