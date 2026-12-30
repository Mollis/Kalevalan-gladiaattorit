package com.kalevalagladiators.render

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MathUtils
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class FilamentMesh(
    val vertexBuffer: VertexBuffer,
    val indexBuffer: IndexBuffer,
    val indexCount: Int,
    val boundingBox: Box
) {
    fun destroy(engine: Engine) {
        engine.destroyVertexBuffer(vertexBuffer)
        engine.destroyIndexBuffer(indexBuffer)
    }
}

/**
 * Generates clean procedural PBR meshes (POSITION + quaternion TANGENTS) and
 * unlit overlay meshes (POSITION only) directly for Google Filament.
 */
object ProceduralMeshFactory {

    /**
     * Builds a lit 3D box centered horizontally at (0, 0) with bottom at y = 0 and top at y = height
     * (or centered vertically when [centerY] is true).
     */
    fun createBox(
        engine: Engine,
        width: Float,
        height: Float,
        depth: Float,
        centerY: Boolean = false
    ): FilamentMesh {
        val hx = width * 0.5f
        val hz = depth * 0.5f
        val y0 = if (centerY) -height * 0.5f else 0f
        val y1 = if (centerY) height * 0.5f else height

        // 6 faces * 4 vertices = 24 vertices (flat crisp normals per face)
        val positions = FloatArray(24 * 3)
        val tangents = ShortArray(24 * 4)
        val indices = ShortArray(36)

        var vIdx = 0
        var iIdx = 0

        fun addFace(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            tx: Float, ty: Float, tz: Float,
            bx: Float, by: Float, bz: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            val base = vIdx
            val quat = FloatArray(4)
            MathUtils.packTangentFrame(tx, ty, tz, bx, by, bz, nx, ny, nz, quat)
            val qx = toSnorm16(quat[0])
            val qy = toSnorm16(quat[1])
            val qz = toSnorm16(quat[2])
            val qw = toSnorm16(quat[3])

            val pts = arrayOf(p0, p1, p2, p3)
            for (p in pts) {
                positions[vIdx * 3] = p[0]
                positions[vIdx * 3 + 1] = p[1]
                positions[vIdx * 3 + 2] = p[2]
                tangents[vIdx * 4] = qx
                tangents[vIdx * 4 + 1] = qy
                tangents[vIdx * 4 + 2] = qz
                tangents[vIdx * 4 + 3] = qw
                vIdx++
            }
            indices[iIdx++] = base.toShort()
            indices[iIdx++] = (base + 1).toShort()
            indices[iIdx++] = (base + 2).toShort()
            indices[iIdx++] = base.toShort()
            indices[iIdx++] = (base + 2).toShort()
            indices[iIdx++] = (base + 3).toShort()
        }

        // Top (+Y)
        addFace(
            floatArrayOf(-hx, y1, hz), floatArrayOf(hx, y1, hz), floatArrayOf(hx, y1, -hz), floatArrayOf(-hx, y1, -hz),
            1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f
        )
        // Bottom (-Y)
        addFace(
            floatArrayOf(-hx, y0, -hz), floatArrayOf(hx, y0, -hz), floatArrayOf(hx, y0, hz), floatArrayOf(-hx, y0, hz),
            1f, 0f, 0f, 0f, 0f, 1f, 0f, -1f, 0f
        )
        // Front (+Z)
        addFace(
            floatArrayOf(-hx, y0, hz), floatArrayOf(hx, y0, hz), floatArrayOf(hx, y1, hz), floatArrayOf(-hx, y1, hz),
            1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f
        )
        // Back (-Z)
        addFace(
            floatArrayOf(hx, y0, -hz), floatArrayOf(-hx, y0, -hz), floatArrayOf(-hx, y1, -hz), floatArrayOf(hx, y1, -hz),
            -1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, -1f
        )
        // Right (+X)
        addFace(
            floatArrayOf(hx, y0, hz), floatArrayOf(hx, y0, -hz), floatArrayOf(hx, y1, -hz), floatArrayOf(hx, y1, hz),
            0f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 0f
        )
        // Left (-X)
        addFace(
            floatArrayOf(-hx, y0, -hz), floatArrayOf(-hx, y0, hz), floatArrayOf(-hx, y1, hz), floatArrayOf(-hx, y1, -hz),
            0f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 0f
        )

        return buildLitMesh(
            engine = engine,
            positions = positions,
            tangents = tangents,
            indices = indices,
            box = Box(0f, (y0 + y1) * 0.5f, 0f, hx, height * 0.5f, hz)
        )
    }

    /**
     * Builds a lit 3D cylinder / tapered pillar with base at y = 0 and top at y = height.
     */
    fun createCylinder(
        engine: Engine,
        radiusBottom: Float,
        radiusTop: Float,
        height: Float,
        segments: Int = 14
    ): FilamentMesh {
        val posList = ArrayList<Float>()
        val tanList = ArrayList<Short>()
        val idxList = ArrayList<Short>()

        fun pushVert(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, tx: Float, ty: Float, tz: Float) {
            posList.add(px); posList.add(py); posList.add(pz)
            val bx = ny * tz - nz * ty
            val by = nz * tx - nx * tz
            val bz = nx * ty - ny * tx
            val q = FloatArray(4)
            MathUtils.packTangentFrame(tx, ty, tz, bx, by, bz, nx, ny, nz, q)
            tanList.add(toSnorm16(q[0]))
            tanList.add(toSnorm16(q[1]))
            tanList.add(toSnorm16(q[2]))
            tanList.add(toSnorm16(q[3]))
        }

        // Side wall
        val sideBase = 0
        for (i in 0..segments) {
            val a = (2.0 * PI * i / segments).toFloat()
            val c = cos(a)
            val s = sin(a)
            // Tangent along circumference
            val tx = -s
            val tz = c
            pushVert(c * radiusBottom, 0f, s * radiusBottom, c, 0f, s, tx, 0f, tz)
            pushVert(c * radiusTop, height, s * radiusTop, c, 0f, s, tx, 0f, tz)
        }
        for (i in 0 until segments) {
            val b = sideBase + i * 2
            idxList.add(b.toShort()); idxList.add((b + 1).toShort()); idxList.add((b + 2).toShort())
            idxList.add((b + 1).toShort()); idxList.add((b + 3).toShort()); idxList.add((b + 2).toShort())
        }

        // Top cap
        val topCenter = posList.size / 3
        pushVert(0f, height, 0f, 0f, 1f, 0f, 1f, 0f, 0f)
        for (i in 0..segments) {
            val a = (2.0 * PI * i / segments).toFloat()
            pushVert(cos(a) * radiusTop, height, sin(a) * radiusTop, 0f, 1f, 0f, 1f, 0f, 0f)
        }
        for (i in 0 until segments) {
            idxList.add(topCenter.toShort())
            idxList.add((topCenter + 1 + i + 1).toShort())
            idxList.add((topCenter + 1 + i).toShort())
        }

        val maxR = maxOf(radiusBottom, radiusTop)
        return buildLitMesh(
            engine = engine,
            positions = posList.toFloatArray(),
            tangents = tanList.toShortArray(),
            indices = idxList.toShortArray(),
            box = Box(0f, height * 0.5f, 0f, maxR, height * 0.5f, maxR)
        )
    }

    /** Unlit horizontal ring at y = 0 for selection halos, destination pads, and Runolaulu rings. */
    fun createFlatRing(
        engine: Engine,
        innerRadius: Float,
        outerRadius: Float,
        segments: Int = 24
    ): FilamentMesh {
        val pos = FloatArray((segments + 1) * 2 * 3)
        val idx = ShortArray(segments * 6)

        for (i in 0..segments) {
            val a = (2.0 * PI * i / segments).toFloat()
            val c = cos(a)
            val s = sin(a)
            val vIn = i * 2
            val vOut = i * 2 + 1
            pos[vIn * 3] = c * innerRadius; pos[vIn * 3 + 1] = 0f; pos[vIn * 3 + 2] = s * innerRadius
            pos[vOut * 3] = c * outerRadius; pos[vOut * 3 + 1] = 0f; pos[vOut * 3 + 2] = s * outerRadius
        }
        var k = 0
        for (i in 0 until segments) {
            val a = i * 2
            val b = a + 1
            val c = a + 2
            val d = a + 3
            idx[k++] = a.toShort(); idx[k++] = c.toShort(); idx[k++] = b.toShort()
            idx[k++] = b.toShort(); idx[k++] = c.toShort(); idx[k++] = d.toShort()
        }
        return buildUnlitMesh(engine, pos, idx, Box(0f, 0f, 0f, outerRadius, 0.05f, outerRadius))
    }

    /** Unlit horizontal unit quad (width x depth) centered at origin on y = 0. */
    fun createFlatQuad(engine: Engine, width: Float, depth: Float): FilamentMesh {
        val hx = width * 0.5f
        val hz = depth * 0.5f
        val pos = floatArrayOf(
            -hx, 0f, hz,
            hx, 0f, hz,
            hx, 0f, -hz,
            -hx, 0f, -hz
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return buildUnlitMesh(engine, pos, idx, Box(0f, 0f, 0f, hx, 0.05f, hz))
    }

    private fun buildLitMesh(
        engine: Engine,
        positions: FloatArray,
        tangents: ShortArray,
        indices: ShortArray,
        box: Box
    ): FilamentMesh {
        val vertexCount = positions.size / 3
        val posBuf = ByteBuffer.allocateDirect(positions.size * 4).order(ByteOrder.nativeOrder())
        posBuf.asFloatBuffer().put(positions)
        posBuf.rewind()

        val tanBuf = ByteBuffer.allocateDirect(tangents.size * 2).order(ByteOrder.nativeOrder())
        tanBuf.asShortBuffer().put(tangents)
        tanBuf.rewind()

        val idxBuf = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder())
        idxBuf.asShortBuffer().put(indices)
        idxBuf.rewind()

        val vb = VertexBuffer.Builder()
            .vertexCount(vertexCount)
            .bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuf)
        vb.setBufferAt(engine, 1, tanBuf)

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuf)

        return FilamentMesh(vb, ib, indices.size, box)
    }

    private fun buildUnlitMesh(
        engine: Engine,
        positions: FloatArray,
        indices: ShortArray,
        box: Box
    ): FilamentMesh {
        val vertexCount = positions.size / 3
        val posBuf = ByteBuffer.allocateDirect(positions.size * 4).order(ByteOrder.nativeOrder())
        posBuf.asFloatBuffer().put(positions)
        posBuf.rewind()

        val idxBuf = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder())
        idxBuf.asShortBuffer().put(indices)
        idxBuf.rewind()

        val vb = VertexBuffer.Builder()
            .vertexCount(vertexCount)
            .bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuf)

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuf)

        return FilamentMesh(vb, ib, indices.size, box)
    }

    private fun toSnorm16(v: Float): Short =
        (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
}
