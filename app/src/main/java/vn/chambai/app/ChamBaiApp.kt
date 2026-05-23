package vn.chambai.app

import android.app.Application
import vn.chambai.feature.backup.BackupFeature
import vn.chambai.feature.communitybank.CommunityBankFeature
import vn.chambai.feature.copydetect.CopyDetectFeature
import vn.chambai.feature.omr.OmrFeature
import vn.chambai.feature.pdf.PdfGeneratorFeature
import vn.chambai.feature.phieu.PhieuFeature

/**
 * Application entry point. Each feature module exposes a `register()`
 * helper that adds itself to [vn.chambai.core.navigation.FeatureRegistry].
 *
 * Adding a new feature = create the module + call its register() here.
 * Nothing else in the app needs to change.
 */
class ChamBaiApp : Application() {

    override fun onCreate() {
        super.onCreate()
        registerFeatures()
    }

    private fun registerFeatures() {
        OmrFeature.register()
        PhieuFeature.register()
        PdfGeneratorFeature.register()
        BackupFeature.register()
        CopyDetectFeature.register()
        CommunityBankFeature.register()
    }
}
