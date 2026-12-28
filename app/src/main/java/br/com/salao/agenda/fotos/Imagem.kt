package br.com.salao.agenda.fotos

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.min

object Imagem {
    /** 16 MB na memória. */
    private const val MAX_PIXELS = 4_000_000L

    /** Quadrado central da imagem, com até [lado] pixels e já na posição certa. Null se não for uma imagem legível. */
    fun quadrada(resolver: ContentResolver, origem: Uri, lado: Int): Bitmap? {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(origem)?.use { BitmapFactory.decodeStream(it, null, medidas) }
        val menor = min(medidas.outWidth, medidas.outHeight)
        if (menor <= 0) return null
        // Reduz já na leitura: uma foto da câmera inteira na memória poderia derrubar o app.
        val opcoes = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (menor / (inSampleSize * 2) >= lado) inSampleSize *= 2
            // Uma panorâmica é estreita e muito comprida: o lado menor sozinho não limita a memória.
            val total = medidas.outWidth.toLong() * medidas.outHeight
            while (total / inSampleSize / inSampleSize > MAX_PIXELS) inSampleSize *= 2
        }
        val lida = resolver.openInputStream(origem)?.use { BitmapFactory.decodeStream(it, null, opcoes) } ?: return null
        val corte = min(lida.width, lida.height)
        val escala = min(1f, lado / corte.toFloat())
        val ajuste = Matrix().apply {
            postScale(escala, escala)
            postRotate(giro(resolver, origem))
        }
        return Bitmap.createBitmap(lida, (lida.width - corte) / 2, (lida.height - corte) / 2, corte, corte, ajuste, true)
    }

    /** A câmera costuma gravar a foto deitada e anotar o giro à parte. */
    private fun giro(resolver: ContentResolver, origem: Uri): Float {
        val orientacao = try {
            resolver.openInputStream(origem)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (e: java.io.IOException) {
            null
        }
        return when (orientacao) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }
}
