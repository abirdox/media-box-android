package com.cryptdox.mediabox.ui.images

import android.app.Activity
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import android.content.ContentValues
import android.os.Environment
import com.cryptdox.mediabox.R

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions

private fun removeBackground(bitmap: Bitmap, onResult: (Bitmap?) -> Unit) {
    val image = InputImage.fromBitmap(bitmap, 0)
    val options = SelfieSegmenterOptions.Builder()
        .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
        .build()
    val segmenter = Segmentation.getClient(options)


    segmenter.process(image)
        .addOnSuccessListener { mask: SegmentationMask ->
            val maskBitmap = mask.buffer
            maskBitmap.rewind()

            val width = mask.width
            val height = mask.height

            // Scale original bitmap to mask size
            val scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

            for (y in 0 until height) {
                for (x in 0 until width) {
                    val foregroundConfidence = maskBitmap.float
                    val pixel = scaledBitmap.getPixel(x, y)

                    if (foregroundConfidence > 0.5f) {
                        // Keep foreground
                        result.setPixel(x, y, pixel)
                    } else {
                        // Background → transparent (or white if you want)
                        result.setPixel(x, y, Color.TRANSPARENT)
                        // Or for white:
                        // result.setPixel(x, y, Color.WHITE)
                    }
                }
            }
            onResult(result)
        }
        .addOnFailureListener { e ->
            e.printStackTrace()
            onResult(null)
        }
}


class RemoveImageBackgroundFragment : Fragment() {

    private lateinit var ivSelected: ImageView
    private lateinit var ivResult: ImageView
    private lateinit var btnUpload: Button
    private lateinit var btnClear: Button
    private lateinit var btnRemoveBg: Button
    private lateinit var btnSave: Button

    private var selectedBitmap: Bitmap? = null
    private var resultBitmap: Bitmap? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val bitmap = MediaStore.Images.Media.getBitmap(requireActivity().contentResolver, it)
            selectedBitmap = bitmap
            ivSelected.setImageBitmap(bitmap)
            ivResult.setImageDrawable(null)
            resultBitmap = null
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_remove_image_background, container, false)

        ivSelected = view.findViewById(R.id.iv_selected_image)
        ivResult = view.findViewById(R.id.iv_result_image)
        btnUpload = view.findViewById(R.id.btn_upload_image)
        btnRemoveBg = view.findViewById(R.id.btn_remove_bg)
        btnSave = view.findViewById(R.id.btn_save_image)
        btnClear = view.findViewById(R.id.btn_clear_upload)

        btnClear.setOnClickListener {
            // Clear both images
            selectedBitmap = null
            resultBitmap = null
            ivSelected.setImageResource(R.drawable.image_placeholder) // show placeholder again
            ivResult.setImageDrawable(null)
            ivResult.setImageResource(R.drawable.image_placeholder)   // show placeholder again
        }


        btnUpload.setOnClickListener { pickImage.launch("image/*") }

        btnRemoveBg.setOnClickListener {
            selectedBitmap?.let { bitmap ->
                removeBackground(bitmap) { result ->
                    if (result != null) {
                        resultBitmap = result
                        ivResult.setImageBitmap(resultBitmap)
                    } else {
                        Toast.makeText(requireContext(), "Background removal failed", Toast.LENGTH_SHORT).show()
                    }
                }
            } ?: Toast.makeText(requireContext(), "Please select an image first", Toast.LENGTH_SHORT).show()
        }


        btnSave.setOnClickListener {
            resultBitmap?.let { bitmap ->
                saveToGallery(bitmap)
            } ?: Toast.makeText(requireContext(), "No image to save", Toast.LENGTH_SHORT).show()
        }

        return view
    }

    // Simple background removal: make white background for demo
//    private fun removeBackground(bitmap: Bitmap): Bitmap {
//        val width = bitmap.width
//        val height = bitmap.height
//        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
//        val canvas = Canvas(result)
//
//        // Fill transparent or white background
//        canvas.drawColor(Color.WHITE) // change to Color.TRANSPARENT for true transparent
//
//        // Here you can use ML Kit / TFLite segmentation instead
//        canvas.drawBitmap(bitmap, 0f, 0f, null)
//        return result
//    }

    private fun saveToGallery(bitmap: Bitmap) {
        val filename = "IMG_${System.currentTimeMillis()}.png"
        var fos: OutputStream? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = requireActivity().contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
            }
            val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            fos = imageUri?.let { resolver.openOutputStream(it) }
        } else {
            val imagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val image = File(imagesDir, filename)
            fos = FileOutputStream(image)
        }

        fos?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            Toast.makeText(requireContext(), "Saved to gallery", Toast.LENGTH_SHORT).show()
        }
    }
}
