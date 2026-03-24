package com.kittenml.tts.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.kittenml.tts.MainViewModel
import com.kittenml.tts.databinding.BottomSheetModelSelectionBinding
import com.kittenml.tts.model.ModelInfo

class ModelSelectionBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetModelSelectionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var adapter: ModelAdapter

    companion object {
        fun newInstance() = ModelSelectionBottomSheet()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetModelSelectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = ModelAdapter(object : ModelAdapter.Listener {
            override fun onDownload(model: ModelInfo) {
                viewModel.startDownload(model)
            }

            override fun onCancel(model: ModelInfo) {
                viewModel.cancelDownload()
            }

            override fun onDelete(model: ModelInfo) {
                viewModel.deleteModel(model.id)
            }

            override fun onSelect(model: ModelInfo) {
                viewModel.switchModel(model.id)
                dismiss()
            }
        })

        binding.modelList.layoutManager = LinearLayoutManager(requireContext())
        binding.modelList.adapter = adapter

        binding.closeButton.setOnClickListener { dismiss() }

        observeViewModel()
        updateAdapterItems()
    }

    private fun observeViewModel() {
        viewModel.modelUiState.observe(viewLifecycleOwner) { updateAdapterItems() }
        viewModel.state.observe(viewLifecycleOwner) { updateAdapterItems() }
    }

    private fun updateAdapterItems() {
        val activeId = viewModel.getSelectedModelId()
        val dlState = viewModel.modelUiState.value

        val items = viewModel.getModelList().map { info ->
            val downloadingState = (dlState as? MainViewModel.ModelUiState.Downloading)
                ?.takeIf { it.modelId == info.id }
            ModelAdapter.ModelItemUiState(
                info = info,
                isDownloaded = viewModel.isModelDownloaded(info.id),
                isActive = info.id == activeId,
                isDownloading = downloadingState != null,
                downloadProgress = downloadingState?.progress ?: 0,
                downloadPhase = downloadingState?.phase ?: ""
            )
        }
        adapter.updateItems(items)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
