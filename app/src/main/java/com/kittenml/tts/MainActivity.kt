package com.kittenml.tts

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.kittenml.tts.databinding.ActivityMainBinding
import com.kittenml.tts.model.ModelInfo
import com.kittenml.tts.ui.ModelSelectionBottomSheet

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupVoiceSpinner()
        setupSlider()
        setupButtons()
        observeViewModel()
    }

    private fun setupVoiceSpinner() {
        val voices = viewModel.getVoices()
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, voices)
        binding.voiceDropdown.setAdapter(adapter)
        binding.voiceDropdown.setText(voices[3], false) // Default: Bruno
    }

    private fun setupSlider() {
        binding.speedSlider.addOnChangeListener { _, value, _ ->
            binding.speedLabel.text = String.format("Speed: %.1fx", value)
        }
        binding.speedLabel.text = "Speed: 1.0x"
    }

    private fun setupButtons() {
        binding.speakButton.setOnClickListener {
            val text = binding.textInput.text?.toString() ?: return@setOnClickListener
            val voice = binding.voiceDropdown.text.toString()
            val speed = binding.speedSlider.value
            viewModel.synthesize(text, voice, speed)
        }

        binding.stopButton.setOnClickListener {
            viewModel.stop()
        }

        binding.exportButton.setOnClickListener {
            val voice = binding.voiceDropdown.text.toString()
            viewModel.exportWav(voice)
        }

        binding.modelChip.setOnClickListener {
            ModelSelectionBottomSheet.newInstance()
                .show(supportFragmentManager, "model_select")
        }
    }

    private fun observeViewModel() {
        viewModel.state.observe(this) { state ->
            val isBusy = state is MainViewModel.State.Synthesizing || state is MainViewModel.State.Playing
            when (state) {
                is MainViewModel.State.Loading -> {
                    binding.progressIndicator.visibility = View.VISIBLE
                    binding.statusText.text = state.message
                    binding.speakButton.isEnabled = false
                    binding.exportButton.isEnabled = false
                    binding.stopButton.isEnabled = false
                    binding.modelChip.isEnabled = false
                }
                is MainViewModel.State.Idle -> {
                    binding.progressIndicator.visibility = View.GONE
                    binding.statusText.text = ""
                    binding.speakButton.isEnabled = true
                    binding.exportButton.isEnabled = viewModel.currentAudio.value != null
                    binding.stopButton.isEnabled = false
                    binding.modelChip.isEnabled = true
                    updateModelChipLabel()
                }
                is MainViewModel.State.Synthesizing -> {
                    binding.progressIndicator.visibility = View.VISIBLE
                    binding.statusText.text = "Synthesizing…"
                    binding.speakButton.isEnabled = false
                    binding.exportButton.isEnabled = false
                    binding.stopButton.isEnabled = false
                    binding.modelChip.isEnabled = false
                }
                is MainViewModel.State.Playing -> {
                    binding.progressIndicator.visibility = View.GONE
                    binding.statusText.text = "Playing…"
                    binding.speakButton.isEnabled = false
                    binding.exportButton.isEnabled = true
                    binding.stopButton.isEnabled = true
                    binding.modelChip.isEnabled = false
                }
                is MainViewModel.State.Error -> {
                    binding.progressIndicator.visibility = View.GONE
                    binding.statusText.text = state.message
                    binding.speakButton.isEnabled = true
                    binding.exportButton.isEnabled = viewModel.currentAudio.value != null
                    binding.stopButton.isEnabled = false
                    binding.modelChip.isEnabled = true
                    Toast.makeText(this, state.message, Toast.LENGTH_LONG).show()
                }
                is MainViewModel.State.ExportSuccess -> {
                    binding.progressIndicator.visibility = View.GONE
                    binding.statusText.text = "Saved to Downloads"
                    binding.modelChip.isEnabled = true
                    Toast.makeText(this, "Saved: ${state.path}", Toast.LENGTH_LONG).show()
                }
            }
        }

        viewModel.currentAudio.observe(this) { audio ->
            binding.waveformView.setSamples(audio ?: floatArrayOf())
            binding.exportButton.isEnabled = audio != null
        }

        viewModel.modelUiState.observe(this) { modelState ->
            when (modelState) {
                is MainViewModel.ModelUiState.Downloading -> {
                    val percent = if (modelState.progress >= 0) " ${modelState.progress}%" else ""
                    binding.modelChip.text = "Downloading…$percent"
                    binding.modelChip.isEnabled = true // Allow opening sheet to cancel
                }
                is MainViewModel.ModelUiState.Error -> {
                    updateModelChipLabel()
                    Toast.makeText(this, modelState.message, Toast.LENGTH_LONG).show()
                }
                is MainViewModel.ModelUiState.Idle -> {
                    updateModelChipLabel()
                }
            }
        }
    }

    private fun updateModelChipLabel() {
        val selectedId = viewModel.getSelectedModelId()
        val info = ModelInfo.findById(selectedId)
        // Extract short name (e.g. "Nano", "Micro", "Mini")
        val shortName = info?.id?.replaceFirstChar { it.uppercase() } ?: selectedId
        binding.modelChip.text = "Model: $shortName"
    }
}
