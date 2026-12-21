package com.roy.android.reader.modules.transfer

import android.content.Context
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row

internal object TransferRowKeys {
  const val HELP = "#wifi"
  const val TOGGLE = "wifiToggle"
  const val SCAN = "scan"
  const val NOTICE = "#how"
}

fun transferRows(context: Context, address: String, paired: Boolean): List<Row> = buildList {
  add(Row(TransferRowKeys.HELP, context.getString(R.string.wifi_help)))
  val running = address.isNotEmpty()
  val action = if (running) R.string.wifi_stop else R.string.wifi_start
  add(Row(TransferRowKeys.TOGGLE, context.getString(action), address, context.getString(R.string.icon_wifi)))
  if (address.startsWith(TRANSFER_URL_PREFIX)) {
    val title = if (paired) R.string.wifi_scan_again else R.string.scanner_title
    val hint = if (paired) R.string.wifi_connected else R.string.wifi_scan_hint
    add(Row(TransferRowKeys.SCAN, context.getString(title), context.getString(hint), context.getString(R.string.icon_search)))
  }
  add(Row(TransferRowKeys.NOTICE, context.getString(R.string.web_notice)))
}
