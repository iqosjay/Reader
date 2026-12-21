package com.roy.android.reader.modules.transfer

import android.content.Context
import com.roy.android.reader.R
import com.roy.android.reader.modules.library.Row

internal object TransferRowKeys {
  const val HELP = "#wifi"
  const val TOGGLE = "wifiToggle"
  const val SCAN = "scan"
  const val NOTICE = "#how"
  const val DIRECT = "#direct"
  const val SEND = "sendBook"
  const val RECEIVE = "receiveBook"
  const val STATUS = "#direct:status"
  const val QR = "#direct:qr"
  const val CANCEL = "cancelTransfer"
}

internal fun transferRows(context: Context, address: String, paired: Boolean, status: DirectStatus): List<Row> = buildList {
  val running = address.isNotEmpty()
  if (!running) {
    add(Row(TransferRowKeys.DIRECT, context.getString(R.string.direct_title)))
    when (status) {
      DirectStatus.Idle         -> Unit
      DirectStatus.Starting     -> add(Row(TransferRowKeys.STATUS, context.getString(R.string.direct_starting)))
      DirectStatus.Connecting   -> add(Row(TransferRowKeys.STATUS, context.getString(R.string.direct_connecting)))
      is DirectStatus.Waiting   -> {
        add(Row(TransferRowKeys.STATUS, status.title, context.getString(R.string.direct_waiting, status.size)))
        add(Row(TransferRowKeys.QR))
      }
      is DirectStatus.Moving    -> {
        val label = if (status.sending) { R.string.direct_sending } else { R.string.direct_receiving }
        add(Row(TransferRowKeys.STATUS, context.getString(label, status.percent), status.name))
      }
      is DirectStatus.Importing -> add(Row(TransferRowKeys.STATUS, context.getString(R.string.import_loading), status.name))
      is DirectStatus.Result    -> add(Row(TransferRowKeys.STATUS, context.getString(status.message), status.detail))
    }
    if (status.busy) {
      add(Row(TransferRowKeys.CANCEL, context.getString(R.string.cancel), icon = context.getString(R.string.icon_cancel)))
      return@buildList
    }
    add(Row(TransferRowKeys.SEND, context.getString(R.string.direct_send), context.getString(R.string.direct_send_hint),
      context.getString(R.string.icon_upload)))
    add(Row(TransferRowKeys.RECEIVE, context.getString(R.string.direct_receive), context.getString(R.string.direct_scan_hint),
      context.getString(R.string.icon_download)))
  }
  add(Row(TransferRowKeys.HELP, context.getString(R.string.wifi_browser), if (running) { context.getString(R.string.wifi_help) } else { "" }))
  val action = if (running) { R.string.wifi_stop } else { R.string.wifi_start }
  val detail = address.ifEmpty { context.getString(R.string.wifi_help) }
  add(Row(TransferRowKeys.TOGGLE, context.getString(action), detail, context.getString(R.string.icon_wifi)))
  if (address.startsWith(TRANSFER_URL_PREFIX)) {
    val title = if (paired) { R.string.wifi_scan_again } else { R.string.scanner_title }
    val hint = if (paired) { R.string.wifi_connected } else { R.string.wifi_scan_hint }
    add(Row(TransferRowKeys.SCAN, context.getString(title), context.getString(hint), context.getString(R.string.icon_search)))
  }
  add(Row(TransferRowKeys.NOTICE, context.getString(R.string.web_notice)))
}
