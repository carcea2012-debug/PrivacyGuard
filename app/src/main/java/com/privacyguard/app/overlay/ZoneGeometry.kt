package com.privacyguard.app.overlay

import android.graphics.Path
import com.privacyguard.app.data.NormPoint
import com.privacyguard.app.data.NormRect
import com.privacyguard.app.data.ZoneShape

/** Construiește conturul zonei vizibile, folosit de filtru, editor și previzualizare. */
object ZoneGeometry {

    const val CORNER_RADIUS_DP = 10f

    fun buildPath(
        path: Path,
        shape: ZoneShape,
        rect: NormRect,
        points: List<NormPoint>,
        width: Float,
        height: Float,
        cornerRadiusPx: Float,
    ) {
        path.reset()
        if (shape == ZoneShape.FREEHAND && points.size >= 3) {
            // Curbe pătratice prin mijlocul segmentelor: contur neted, fără colțuri.
            val first = points[0]
            path.moveTo(first.x * width, first.y * height)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val cur = points[i]
                path.quadTo(
                    prev.x * width,
                    prev.y * height,
                    (prev.x + cur.x) / 2f * width,
                    (prev.y + cur.y) / 2f * height,
                )
            }
            val last = points[points.size - 1]
            path.lineTo(last.x * width, last.y * height)
            path.close()
        } else {
            path.addRoundRect(
                rect.left * width,
                rect.top * height,
                rect.right * width,
                rect.bottom * height,
                cornerRadiusPx,
                cornerRadiusPx,
                Path.Direction.CW,
            )
        }
    }
}
