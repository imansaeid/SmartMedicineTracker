package com.medicineapp.ui.add

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import com.google.android.material.snackbar.Snackbar
import com.google.mlkit.vision.common.InputImage
import com.medicineapp.R
import com.medicineapp.databinding.FragmentScanBinding
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.collectWhileStarted

class ScanFragment : Fragment() {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!
    private val vm: ScanViewModel by viewModels()
    private val addVm: AddMedicineViewModel by navGraphViewModels(R.id.add_medicine_graph)

    private var imageCapture: ImageCapture? = null
    private var cameraStarted = false

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera() else showPermissionHint()
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val image = runCatching { InputImage.fromFilePath(requireContext(), uri) }.getOrNull() ?: return@registerForActivityResult
        binding.still.setImageURI(uri)
        binding.still.isVisible = true
        vm.process(image)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnClose.setOnClickListener { findNavController().navigateUp() }
        binding.btnCapture.setOnClickListener { capture() }
        binding.btnGallery.setOnClickListener { pickImage.launch("image/*") }
        binding.btnAgain.setOnClickListener {
            binding.still.isVisible = false
            vm.reset()
        }
        binding.btnUse.button.setOnClickListener { vm.useResult() }

        cameraStarted = false
        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)

        collectWhileStarted(vm.state) { render(it) }
        collectWhileStarted(vm.picked) { m ->
            addVm.selectFromScan(m.catalogId, m.name, m.ingredient)
            findNavController().navigateUp()
        }
    }

    private fun render(s: ScanState) {
        binding.captureGroup.isVisible = s is ScanState.Ready
        binding.frame.isVisible = s is ScanState.Ready || s is ScanState.Reading
        binding.workingGroup.isVisible = s is ScanState.Reading || s is ScanState.Identifying
        binding.resultGroup.isVisible = s is ScanState.Result
        binding.btnAgain.isVisible = s is ScanState.Result || s is ScanState.Failed
        binding.error.show(
            when (s) {
                is ScanState.Failed -> getString(s.messageRes)
                is ScanState.Result -> s.errorRes?.let(::getString)
                else -> null
            }
        )
        when (s) {
            ScanState.Reading -> binding.workingText.setText(R.string.scan_reading)
            ScanState.Identifying -> binding.workingText.setText(R.string.scan_identifying)
            is ScanState.Result -> {
                binding.resultName.text = s.name
                binding.resultIngredient.text = s.ingredient?.let { getString(R.string.scan_ingredient, it) } ?: ""
                binding.resultIngredient.isVisible = s.ingredient != null
                bindConfidence(s.confidence)
                binding.btnUse.setLoading(s.saving, R.string.scan_use)
                binding.btnAgain.isEnabled = !s.saving
            }
            else -> Unit
        }
    }

    private fun bindConfidence(raw: String?) {
        val c = raw?.trim()?.lowercase()
        val (text, bg, fg) = when {
            c == null -> Triple(null, 0, 0)
            c.startsWith("high") -> Triple(R.string.scan_conf_high, R.color.success_bg, R.color.success_fg)
            c.startsWith("med") -> Triple(R.string.scan_conf_medium, R.color.medium_bg, R.color.medium_fg)
            else -> Triple(R.string.scan_conf_low, R.color.high_bg, R.color.high_fg)
        }
        binding.confidence.isVisible = text != null
        if (text != null) {
            binding.confidence.setText(text)
            binding.confidence.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), bg))
            binding.confidence.setTextColor(ContextCompat.getColor(requireContext(), fg))
        }
    }

    // ── Camera ───────────────────────────────────────
    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true
        val ctx = requireContext()
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val b = _binding ?: return@addListener
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(b.preview.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(viewLifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                imageCapture = capture
            }.onFailure { showPermissionHint() }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun capture() {
        val capture = imageCapture ?: run {
            if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        binding.btnCapture.isEnabled = false
        capture.takePicture(ContextCompat.getMainExecutor(requireContext()), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(proxy: ImageProxy) {
                val b = _binding
                if (b == null) { proxy.close(); return }
                b.btnCapture.isEnabled = true
                val bitmap = proxy.toBitmap().rotate(proxy.imageInfo.rotationDegrees)
                proxy.close()
                b.still.setImageBitmap(bitmap)
                b.still.isVisible = true
                vm.process(InputImage.fromBitmap(bitmap, 0))
            }

            override fun onError(exception: ImageCaptureException) {
                _binding?.btnCapture?.isEnabled = true
                Snackbar.make(binding.root, R.string.error_generic, Snackbar.LENGTH_SHORT).show()
            }
        })
    }

    private fun Bitmap.rotate(degrees: Int): Bitmap =
        if (degrees == 0) this else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    private fun showPermissionHint() {
        binding.hint.setText(R.string.scan_permission)
        binding.btnCapture.isEnabled = false
        Snackbar.make(binding.root, R.string.scan_permission, Snackbar.LENGTH_LONG)
            .setAction(R.string.scan_open_settings) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null))
                )
            }.show()
    }

    override fun onResume() {
        super.onResume()
        if (!cameraStarted && hasCameraPermission()) {
            binding.hint.setText(R.string.scan_hint)
            binding.btnCapture.isEnabled = true
            startCamera()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        imageCapture = null
        _binding = null
    }
}
