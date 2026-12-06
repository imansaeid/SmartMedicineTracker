package com.medicineapp.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import com.google.android.material.snackbar.Snackbar
import com.google.mlkit.vision.common.InputImage
import com.medicineapp.R
import com.medicineapp.databinding.FragmentScanInfoBinding
import com.medicineapp.util.collectWhileStarted

class ScanInfoFragment : Fragment() {

    private var _binding: FragmentScanInfoBinding? = null
    private val binding get() = _binding!!
    private val vm: ScanInfoViewModel by viewModels()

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
        _binding = FragmentScanInfoBinding.inflate(inflater, container, false)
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
        binding.btnRetry.setOnClickListener {
            binding.still.isVisible = false
            vm.reset()
        }
        binding.btnAddToMedicines.setOnClickListener {
            // Navigate back and open Add Medicine flow
            findNavController().navigateUp()
            (activity as? com.medicineapp.ui.MainActivity)?.openAddMedicine()
        }

        cameraStarted = false
        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)

        collectWhileStarted(vm.state) { render(it) }
    }

    private fun render(s: ScanInfoState) {
        val b = _binding ?: return
        b.captureGroup.isVisible = s is ScanInfoState.Ready
        b.frame.isVisible = s is ScanInfoState.Ready || s is ScanInfoState.Reading
        b.workingGroup.isVisible = s is ScanInfoState.Reading || s is ScanInfoState.Identifying
        b.resultGroup.isVisible = s is ScanInfoState.Found
        b.errorGroup.isVisible = s is ScanInfoState.Failed

        when (s) {
            ScanInfoState.Reading -> b.workingText.setText(R.string.scan_reading)
            ScanInfoState.Identifying -> b.workingText.setText(R.string.scan_identifying)
            is ScanInfoState.Found -> {
                val m = s.medicine
                b.resultName.text = listOfNotNull(m.name, m.strength).joinToString(" ")
                b.resultStrength.isVisible = m.strength != null
                b.resultStrength.text = m.strength

                b.rowIngredient.isVisible = !m.activeIngredient.isNullOrBlank()
                b.resultIngredient.text = m.activeIngredient

                b.rowForm.isVisible = !m.form.isNullOrBlank()
                b.resultForm.text = m.form?.replaceFirstChar { it.uppercase() }

                b.rowDescription.isVisible = !m.description.isNullOrBlank()
                b.resultDescription.text = m.description
            }
            is ScanInfoState.Failed -> b.errorText.setText(s.messageRes)
            else -> Unit
        }
    }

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
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null)))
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
