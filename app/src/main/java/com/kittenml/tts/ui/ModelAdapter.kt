package com.kittenml.tts.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.kittenml.tts.databinding.ItemModelBinding
import com.kittenml.tts.model.ModelInfo

class ModelAdapter(private val listener: Listener) :
    RecyclerView.Adapter<ModelAdapter.ViewHolder>() {

    interface Listener {
        fun onDownload(model: ModelInfo)
        fun onCancel(model: ModelInfo)
        fun onDelete(model: ModelInfo)
        fun onSelect(model: ModelInfo)
    }

    data class ModelItemUiState(
        val info: ModelInfo,
        val isDownloaded: Boolean,
        val isActive: Boolean,
        val isDownloading: Boolean,
        val downloadProgress: Int,
        val downloadPhase: String
    )

    private val items = mutableListOf<ModelItemUiState>()

    fun updateItems(newItems: List<ModelItemUiState>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemModelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemModelBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ModelItemUiState) {
            binding.modelName.text = item.info.displayName
            binding.modelSize.text = "~${item.info.approximateSizeMb} MB"

            when {
                item.isDownloading -> {
                    // Show progress
                    binding.downloadProgress.visibility = View.VISIBLE
                    binding.downloadPhase.visibility = View.VISIBLE
                    binding.cancelButton.visibility = View.VISIBLE
                    binding.downloadButton.visibility = View.GONE
                    binding.selectButton.visibility = View.GONE
                    binding.deleteButton.visibility = View.GONE
                    binding.activeLabel.visibility = View.GONE

                    if (item.downloadProgress >= 0) {
                        binding.downloadProgress.isIndeterminate = false
                        binding.downloadProgress.progress = item.downloadProgress
                    } else {
                        binding.downloadProgress.isIndeterminate = true
                    }
                    binding.downloadPhase.text = if (item.downloadProgress >= 0) {
                        "${item.downloadPhase} (${item.downloadProgress}%)"
                    } else {
                        item.downloadPhase
                    }

                    binding.cancelButton.setOnClickListener { listener.onCancel(item.info) }
                }

                item.isDownloaded && item.isActive -> {
                    // Currently active model
                    binding.downloadProgress.visibility = View.GONE
                    binding.downloadPhase.visibility = View.GONE
                    binding.cancelButton.visibility = View.GONE
                    binding.downloadButton.visibility = View.GONE
                    binding.selectButton.visibility = View.GONE
                    binding.activeLabel.visibility = View.VISIBLE

                    // Nano cannot be deleted
                    if (item.info.isBundled) {
                        binding.deleteButton.visibility = View.GONE
                    } else {
                        binding.deleteButton.visibility = View.VISIBLE
                        binding.deleteButton.setOnClickListener { listener.onDelete(item.info) }
                    }
                }

                item.isDownloaded -> {
                    // Downloaded but not active
                    binding.downloadProgress.visibility = View.GONE
                    binding.downloadPhase.visibility = View.GONE
                    binding.cancelButton.visibility = View.GONE
                    binding.downloadButton.visibility = View.GONE
                    binding.activeLabel.visibility = View.GONE
                    binding.selectButton.visibility = View.VISIBLE
                    binding.deleteButton.visibility = View.VISIBLE

                    binding.selectButton.setOnClickListener { listener.onSelect(item.info) }
                    binding.deleteButton.setOnClickListener { listener.onDelete(item.info) }
                }

                else -> {
                    // Not downloaded
                    binding.downloadProgress.visibility = View.GONE
                    binding.downloadPhase.visibility = View.GONE
                    binding.cancelButton.visibility = View.GONE
                    binding.selectButton.visibility = View.GONE
                    binding.deleteButton.visibility = View.GONE
                    binding.activeLabel.visibility = View.GONE
                    binding.downloadButton.visibility = View.VISIBLE

                    binding.downloadButton.setOnClickListener { listener.onDownload(item.info) }
                }
            }
        }
    }
}
