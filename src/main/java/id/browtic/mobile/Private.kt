package id.browtic.mobile

import android.webkit.WebView

class Private : Main() {
    companion object {
        private var configured = false
        fun initStorage() {
            if (!configured) {
                WebView.setDataDirectorySuffix("samaran")
                configured = true
            }
        }
    }
}
