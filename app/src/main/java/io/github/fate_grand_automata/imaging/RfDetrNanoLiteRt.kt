/*
 * RF-DETR Nano LiteRT Android adapter.
 *
 * The model architecture and inference pipeline are adapted from the Apache-2.0
 * Google AI Edge LiteRT sample:
 * https://github.com/google-ai-edge/litert-samples
 *
 * Model weights:
 * https://huggingface.co/litert-community/RF-DETR-Nano-LiteRT
 * Model and weights license: Apache-2.0.
 */
package io.github.fate_grand_automata.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import java.io.Closeable
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Fully local RF-DETR Nano inference.
 *
 * Two LiteRT graphs run through the on-device GPU: graph A produces encoder proposals,
 * a small CPU top-k selects 300 references, and graph B produces final COCO detections.
 * The current frame is evaluated as two overlapping square tiles to preserve player/ball
 * pixel size in wide 16:9 FC Mobile captures.
 */
class RfDetrNanoLiteRt(
    context: Context,
    private val accelerator: Accelerator = Accelerator.GPU,
    private val scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD
) : Closeable {
    private val graphA: CompiledModel
    private val graphB: CompiledModel
    private val graphAInputs: List<TensorBuffer>
    private val graphAOutputs: List<TensorBuffer>
    private val graphBInputs: List<TensorBuffer>
    private val graphBOutputs: List<TensorBuffer>

    private val graphAClassSlot: Int
    private val graphACoordSlot: Int
    private val graphAMemorySlot: Int
    private val graphBMemorySlot: Int
    private val graphBReferenceSlot: Int
    private val graphBBoxSlot: Int
    private val graphBLogitsSlot: Int

    private var closed = false
    private val ownedResources = mutableListOf<AutoCloseable>()
    val activeAccelerator: Accelerator

    init {
        require(scoreThreshold in 0.05f..0.95f)
        val created = mutableListOf<AutoCloseable>()
        try {
            var selectedA: CompiledModel? = null
            var selectedB: CompiledModel? = null
            var selected: Accelerator? = null
            val candidates = if (accelerator == Accelerator.GPU) {
                listOf(Accelerator.GPU, Accelerator.CPU)
            } else {
                listOf(accelerator)
            }
            var lastFailure: Throwable? = null
            for (candidate in candidates) {
                var candidateA: CompiledModel? = null
                try {
                    candidateA = CompiledModel.create(
                        context.assets,
                        "$ASSET_DIRECTORY/$MODEL_A",
                        CompiledModel.Options(candidate),
                        null
                    )
                    val candidateB = CompiledModel.create(
                        context.assets,
                        "$ASSET_DIRECTORY/$MODEL_B",
                        CompiledModel.Options(candidate),
                        null
                    )
                    selectedA = candidateA
                    selectedB = candidateB
                    selected = candidate
                    break
                } catch (failure: Throwable) {
                    candidateA?.let { runCatching { it.close() } }
                    lastFailure = failure
                }
            }

            graphA = requireNotNull(selectedA) {
                "LiteRT could not compile RF-DETR on GPU or CPU: ${lastFailure?.message}"
            }.also(created::add)
            graphB = requireNotNull(selectedB) {
                "LiteRT could not compile RF-DETR graph B: ${lastFailure?.message}"
            }.also(created::add)
            activeAccelerator = requireNotNull(selected)

            graphAInputs = graphA.createInputBuffers().also(created::addAll)
            graphAOutputs = graphA.createOutputBuffers().also(created::addAll)
            graphBInputs = graphB.createInputBuffers().also(created::addAll)
            graphBOutputs = graphB.createOutputBuffers().also(created::addAll)

            graphAClassSlot = findSlot(graphAOutputs, NUM_PROPOSALS * NUM_CLASSES)
            graphACoordSlot = findSlot(graphAOutputs, NUM_PROPOSALS * BOX_VALUES)
            graphAMemorySlot = findSlot(graphAOutputs, NUM_PROPOSALS * HIDDEN_SIZE)
            graphBMemorySlot = findSlot(graphBInputs, NUM_PROPOSALS * HIDDEN_SIZE)
            graphBReferenceSlot = findSlot(graphBInputs, NUM_QUERIES * BOX_VALUES)
            graphBBoxSlot = findSlot(graphBOutputs, NUM_QUERIES * BOX_VALUES)
            graphBLogitsSlot = findSlot(graphBOutputs, NUM_QUERIES * NUM_CLASSES)
        } catch (failure: Throwable) {
            created.asReversed().forEach { runCatching { it.close() } }
            throw failure
        }
        ownedResources.addAll(created)
    }

    data class Detection(
        val cocoClassId: Int,
        val confidence: Float,
        val centerX: Double,
        val centerY: Double,
        val width: Double,
        val height: Double
    )

    data class FrameResult(
        val detections: List<Detection>,
        val inferenceMs: Long,
        val tileCount: Int
    ) {
        val people: List<Detection> get() = detections.filter { it.cocoClassId == COCO_PERSON }
        val balls: List<Detection> get() = detections.filter { it.cocoClassId == COCO_SPORTS_BALL }
    }

    @Synchronized
    fun detect(source: Bitmap): FrameResult {
        check(!closed) { "RF-DETR LiteRT model is closed" }
        require(source.width > 0 && source.height > 0) { "Screenshot bitmap is empty" }

        val startedAt = System.nanoTime()
        val tileSize = min(source.width, source.height)
        val starts = tileStarts(source.width, tileSize)
        val detections = mutableListOf<Detection>()

        for (startX in starts) {
            val tile = Bitmap.createBitmap(source, startX, 0, tileSize, tileSize)
            try {
                detections += detectTile(tile).map { detection ->
                    detection.copy(
                        centerX = ((startX + detection.centerX * tileSize) / source.width).coerceIn(0.0, 1.0),
                        centerY = (detection.centerY * tileSize / source.height).coerceIn(0.0, 1.0),
                        width = (detection.width * tileSize / source.width).coerceIn(0.0, 1.0),
                        height = (detection.height * tileSize / source.height).coerceIn(0.0, 1.0)
                    )
                }
            } finally {
                tile.recycle()
            }
        }

        val merged = nonMaximumSuppression(detections, CROSS_TILE_IOU_THRESHOLD)
        return FrameResult(
            detections = merged,
            inferenceMs = (System.nanoTime() - startedAt) / 1_000_000L,
            tileCount = starts.size
        )
    }

    private fun detectTile(tile: Bitmap): List<Detection> {
        val resized = Bitmap.createScaledBitmap(tile, INPUT_SIZE, INPUT_SIZE, true)
        val input = try {
            preprocess(resized)
        } finally {
            if (resized !== tile) resized.recycle()
        }

        graphAInputs[0].writeFloat(input)
        graphA.run(graphAInputs, graphAOutputs)

        val encoderClasses = graphAOutputs[graphAClassSlot].readFloat()
        val encoderCoordinates = graphAOutputs[graphACoordSlot].readFloat()
        val memory = graphAOutputs[graphAMemorySlot].readFloat()
        val references = selectReferencePoints(encoderClasses, encoderCoordinates)

        graphBInputs[graphBMemorySlot].writeFloat(memory)
        graphBInputs[graphBReferenceSlot].writeFloat(references)
        graphB.run(graphBInputs, graphBOutputs)

        val boxes = graphBOutputs[graphBBoxSlot].readFloat()
        val logits = graphBOutputs[graphBLogitsSlot].readFloat()
        return decode(boxes, logits, scoreThreshold)
    }

    private fun preprocess(bitmap: Bitmap): FloatArray {
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        val planeSize = INPUT_SIZE * INPUT_SIZE
        val chw = FloatArray(3 * planeSize)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            chw[index] = (Color.red(pixel) / 255.0f - MEAN[0]) / STD[0]
            chw[planeSize + index] = (Color.green(pixel) / 255.0f - MEAN[1]) / STD[1]
            chw[2 * planeSize + index] = (Color.blue(pixel) / 255.0f - MEAN[2]) / STD[2]
        }
        return chw
    }

    private fun selectReferencePoints(
        encoderClasses: FloatArray,
        encoderCoordinates: FloatArray
    ): FloatArray {
        require(encoderClasses.size == NUM_PROPOSALS * NUM_CLASSES) {
            "Unexpected RF-DETR encoder class tensor size: ${encoderClasses.size}"
        }
        require(encoderCoordinates.size == NUM_PROPOSALS * BOX_VALUES) {
            "Unexpected RF-DETR encoder coordinate tensor size: ${encoderCoordinates.size}"
        }

        val proposalScores = FloatArray(NUM_PROPOSALS)
        for (proposal in 0 until NUM_PROPOSALS) {
            var maximum = -Float.MAX_VALUE
            val offset = proposal * NUM_CLASSES
            for (classIndex in 0 until NUM_CLASSES) {
                maximum = max(maximum, encoderClasses[offset + classIndex])
            }
            proposalScores[proposal] = maximum
        }

        val selected = (0 until NUM_PROPOSALS)
            .sortedByDescending { proposalScores[it] }
            .take(NUM_QUERIES)
        val references = FloatArray(NUM_QUERIES * BOX_VALUES)
        selected.forEachIndexed { index, proposal ->
            val sourceOffset = proposal * BOX_VALUES
            val destinationOffset = index * BOX_VALUES
            for (coordinate in 0 until BOX_VALUES) {
                references[destinationOffset + coordinate] = encoderCoordinates[sourceOffset + coordinate]
            }
        }
        return references
    }

    private fun decode(
        boxes: FloatArray,
        logits: FloatArray,
        threshold: Float
    ): List<Detection> {
        require(boxes.size == NUM_QUERIES * BOX_VALUES) {
            "Unexpected RF-DETR box tensor size: ${boxes.size}"
        }
        require(logits.size == NUM_QUERIES * NUM_CLASSES) {
            "Unexpected RF-DETR logit tensor size: ${logits.size}"
        }

        val candidates = ArrayList<Detection>()
        for (query in 0 until NUM_QUERIES) {
            val classOffset = query * NUM_CLASSES
            var bestLogit = -Float.MAX_VALUE
            var bestClass = -1
            for (classIndex in 1 until NUM_CLASSES) {
                val value = logits[classOffset + classIndex]
                if (value > bestLogit) {
                    bestLogit = value
                    bestClass = classIndex
                }
            }
            if (bestClass != COCO_PERSON && bestClass != COCO_SPORTS_BALL) continue

            val confidence = (1.0 / (1.0 + exp(-bestLogit.toDouble()))).toFloat()
            if (confidence < threshold) continue

            val offset = query * BOX_VALUES
            val cx = boxes[offset]
            val cy = boxes[offset + 1]
            val width = boxes[offset + 2]
            val height = boxes[offset + 3]
            if (width <= 0f || height <= 0f) continue

            candidates += Detection(
                cocoClassId = bestClass,
                confidence = confidence,
                centerX = cx.toDouble(),
                centerY = cy.toDouble(),
                width = width.toDouble(),
                height = height.toDouble()
            )
        }
        return nonMaximumSuppression(candidates, NMS_IOU_THRESHOLD)
    }

    private fun nonMaximumSuppression(
        candidates: List<Detection>,
        iouThreshold: Double
    ): List<Detection> {
        val output = mutableListOf<Detection>()
        for (classId in candidates.map { it.cocoClassId }.distinct()) {
            val sorted = candidates.filter { it.cocoClassId == classId }
                .sortedByDescending { it.confidence }
            val suppressed = BooleanArray(sorted.size)
            for (i in sorted.indices) {
                if (suppressed[i]) continue
                val best = sorted[i]
                output += best
                for (j in i + 1 until sorted.size) {
                    if (!suppressed[j] && intersectionOverUnion(best, sorted[j]) > iouThreshold) {
                        suppressed[j] = true
                    }
                }
            }
        }
        return output.sortedByDescending { it.confidence }
    }

    private fun intersectionOverUnion(a: Detection, b: Detection): Double {
        val aLeft = a.centerX - a.width / 2.0
        val aTop = a.centerY - a.height / 2.0
        val aRight = a.centerX + a.width / 2.0
        val aBottom = a.centerY + a.height / 2.0
        val bLeft = b.centerX - b.width / 2.0
        val bTop = b.centerY - b.height / 2.0
        val bRight = b.centerX + b.width / 2.0
        val bBottom = b.centerY + b.height / 2.0
        val intersectionWidth = max(0.0, min(aRight, bRight) - max(aLeft, bLeft))
        val intersectionHeight = max(0.0, min(aBottom, bBottom) - max(aTop, bTop))
        val intersection = intersectionWidth * intersectionHeight
        val union = a.width * a.height + b.width * b.height - intersection
        return if (union <= 0.0) 0.0 else intersection / union
    }

    private fun findSlot(buffers: List<TensorBuffer>, floatCount: Int): Int {
        val slot = buffers.indexOfFirst { buffer -> buffer.readFloat().size == floatCount }
        check(slot >= 0) { "RF-DETR LiteRT tensor with $floatCount floats was not found" }
        return slot
    }

    override fun close() {
        if (closed) return
        closed = true
        ownedResources.asReversed().forEach { runCatching { it.close() } }
        ownedResources.clear()
    }

    companion object {
        const val ASSET_DIRECTORY = "fc_mobile_ai"
        const val MODEL_A = "rfdetr_graphA_fp16.tflite"
        const val MODEL_B = "rfdetr_graphB_fp16.tflite"
        const val INPUT_SIZE = 384
        const val NUM_PROPOSALS = 576
        const val NUM_QUERIES = 300
        const val NUM_CLASSES = 91
        const val HIDDEN_SIZE = 256
        const val BOX_VALUES = 4

        // COCO category IDs: person = 1, sports ball = 37.
        const val COCO_PERSON = 1
        const val COCO_SPORTS_BALL = 37

        private const val DEFAULT_SCORE_THRESHOLD = 0.38f
        private const val NMS_IOU_THRESHOLD = 0.60
        private const val CROSS_TILE_IOU_THRESHOLD = 0.52

        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        /**
         * Overlapping square crops cover the entire pitch of a wide landscape frame.
         * For 2048x916, the three tiles start at x=0, 566 and 1132, so the right wing
         * is not silently discarded by a two-tile shortcut.
         */
        fun tileStarts(sourceWidth: Int, tileSize: Int): List<Int> {
            require(sourceWidth > 0 && tileSize > 0)
            if (sourceWidth <= tileSize) return listOf(0)
            val tileCount = kotlin.math.ceil(sourceWidth.toDouble() / tileSize).toInt()
            val maxStart = sourceWidth - tileSize
            return (0 until tileCount).map { index ->
                (index.toDouble() * maxStart / (tileCount - 1)).toInt()
            }.distinct()
        }

        fun sigmoid(value: Float): Float =
            (1.0 / (1.0 + exp(-value.toDouble()))).toFloat()
    }
}
