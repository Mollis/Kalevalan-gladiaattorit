package com.kalevalagladiators.render

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.filamat.MaterialBuilder
import java.nio.ByteBuffer
import kotlin.math.pow

/**
 * Compiles and caches runtime Filament PBR & Overlay materials using filamat-android.
 * Zero external matc build step needed during rapid prototyping, while supporting
 * gltfio .glb models seamlessly alongside procedural meshes.
 */
class KalevalaMaterialLibrary(private val engine: Engine) {

    val litMaterial: Material
    val overlayMaterial: Material

    private val instances = ArrayList<MaterialInstance>()

    init {
        ensureFilamatInitialized()
        litMaterial = buildLitMaterial()
        overlayMaterial = buildOverlayMaterial()
    }

    private fun buildLitMaterial(): Material {
        val pkg = MaterialBuilder()
            .name("kalevala_lit_pbr")
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.OPENGL)
            .shading(MaterialBuilder.Shading.LIT)
            .blending(MaterialBuilder.BlendingMode.OPAQUE)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "baseColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "roughnessVal")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "metallicVal")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "emissiveVal")
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    material.baseColor = materialParams.baseColor;
                    material.roughness = materialParams.roughnessVal;
                    material.metallic = materialParams.metallicVal;
                    material.emissive = materialParams.emissiveVal;
                }
                """.trimIndent()
            )
            .build()

        check(pkg.isValid) { "Failed to compile Filament lit PBR material" }
        val buf: ByteBuffer = pkg.buffer
        return Material.Builder().payload(buf, buf.remaining()).build(engine)
    }

    private fun buildOverlayMaterial(): Material {
        val pkg = MaterialBuilder()
            .name("kalevala_unlit_overlay")
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.OPENGL)
            .shading(MaterialBuilder.Shading.UNLIT)
            .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
            .doubleSided(true)
            .depthWrite(false)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "overlayColor")
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    material.baseColor = materialParams.overlayColor;
                }
                """.trimIndent()
            )
            .build()

        check(pkg.isValid) { "Failed to compile Filament unlit overlay material" }
        val buf: ByteBuffer = pkg.buffer
        return Material.Builder().payload(buf, buf.remaining()).build(engine)
    }

    fun createLitInstance(
        argbHex: Long,
        roughness: Float = 0.72f,
        metallic: Float = 0.1f,
        emissiveHex: Long = 0xFF000000,
        emissiveIntensity: Float = 0f
    ): MaterialInstance {
        val inst = litMaterial.createInstance()
        val (r, g, b) = hexToLinearRgb(argbHex)
        inst.setParameter("baseColor", r, g, b, 1f)
        inst.setParameter("roughnessVal", roughness.coerceIn(0.05f, 1f))
        inst.setParameter("metallicVal", metallic.coerceIn(0f, 1f))
        val (er, eg, eb) = hexToLinearRgb(emissiveHex)
        inst.setParameter("emissiveVal", er * emissiveIntensity, eg * emissiveIntensity, eb * emissiveIntensity, 0f)
        instances.add(inst)
        return inst
    }

    fun createOverlayInstance(argbHex: Long, alpha: Float = 0.85f): MaterialInstance {
        val inst = overlayMaterial.createInstance()
        val (r, g, b) = hexToLinearRgb(argbHex)
        // Premultiplied alpha for Filament TRANSPARENT unlit overlays
        inst.setParameter("overlayColor", r * alpha, g * alpha, b * alpha, alpha)
        instances.add(inst)
        return inst
    }

    fun updateOverlayColor(inst: MaterialInstance, argbHex: Long, alpha: Float) {
        val (r, g, b) = hexToLinearRgb(argbHex)
        inst.setParameter("overlayColor", r * alpha, g * alpha, b * alpha, alpha)
    }

    fun updateLitEmissive(inst: MaterialInstance, argbHex: Long, intensity: Float) {
        val (r, g, b) = hexToLinearRgb(argbHex)
        inst.setParameter("emissiveVal", r * intensity, g * intensity, b * intensity, 0f)
    }

    fun destroy() {
        for (inst in instances) {
            engine.destroyMaterialInstance(inst)
        }
        instances.clear()
        engine.destroyMaterial(litMaterial)
        engine.destroyMaterial(overlayMaterial)
    }

    companion object {
        @Volatile
        private var filamatReady = false

        private fun ensureFilamatInitialized() {
            if (!filamatReady) {
                synchronized(this) {
                    if (!filamatReady) {
                        MaterialBuilder.init()
                        filamatReady = true
                    }
                }
            }
        }

        fun hexToLinearRgb(argbHex: Long): Triple<Float, Float, Float> {
            val sr = ((argbHex shr 16) and 0xFF) / 255f
            val sg = ((argbHex shr 8) and 0xFF) / 255f
            val sb = (argbHex and 0xFF) / 255f
            return Triple(srgbToLinear(sr), srgbToLinear(sg), srgbToLinear(sb))
        }

        private fun srgbToLinear(c: Float): Float = c.toDouble().pow(2.2).toFloat()
    }
}
