package com.parallax.player.vault

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.parallax.core.vault.VaultReader
import java.io.IOException
import java.io.RandomAccessFile

/** Plays a vault item by decrypting the segments the player asks for, in memory. */
@OptIn(UnstableApi::class)
class VaultDataSource(private val vault: Vault) : BaseDataSource(/* isNetwork = */ false) {
    private var reader: VaultReader? = null
    private var file: RandomAccessFile? = null
    private var uri: Uri? = null
    private var position = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val id = dataSpec.uri.authority ?: throw IOException("No vault item")
        val (r, f) = vault.openForPlayback(id)
        reader = r
        file = f
        position = dataSpec.position
        if (position > r.plainSize) throw IOException("Position beyond end")
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else r.plainSize - position
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val r = reader ?: throw IOException("Not open")
        val n = r.read(position, buffer, offset, minOf(length.toLong(), remaining).toInt())
        if (n < 0) return C.RESULT_END_OF_INPUT
        position += n
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        try { file?.close() } finally {
            file = null
            reader = null
            uri = null
            if (opened) { opened = false; transferEnded() }
        }
    }
}

/** Sends vault addresses to [VaultDataSource] and everything else to the normal data source. */
@OptIn(UnstableApi::class)
class RoutingDataSource(private val normal: DataSource, private val vaultSource: DataSource) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        normal.addTransferListener(transferListener)
        vaultSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val ds = if (dataSpec.uri.scheme == VAULT_SCHEME) vaultSource else normal
        active = ds
        return ds.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (active ?: throw IOException("Not open")).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try { active?.close() } finally { active = null }
    }

    class Factory(private val normal: DataSource.Factory, private val vault: Vault) : DataSource.Factory {
        override fun createDataSource(): DataSource = RoutingDataSource(normal.createDataSource(), VaultDataSource(vault))
    }
}
