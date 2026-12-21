package com.roy.android.reader.modules.transfer

import android.os.Bundle
import com.roy.android.reader.data.Repository
import com.roy.android.reader.modules.library.ListViewModel
import kotlinx.coroutines.flow.combine

class TransferViewModel : ListViewModel() {
  var pendingStart = false

  override fun rows(repo: Repository, args: Bundle) =
    combine(repo.transfer.status, repo.transfer.paired) { address, paired ->
      transferRows(repo.strings, address, paired)
    }
}
