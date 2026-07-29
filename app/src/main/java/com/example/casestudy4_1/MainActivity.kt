// app/src/main/java/project/background/MainActivity.kt
package project.background

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.work.*
import project.background.databinding.ActivityMainBinding
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var viewModel: MainViewModel
    private lateinit var workManager: WorkManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            binding = ActivityMainBinding.inflate(layoutInflater)
            setContentView(binding.root)

            workManager = WorkManager.getInstance(this)

            // Initialize ViewModel
            viewModel = ViewModelProvider(this)[MainViewModel::class.java]

            // Initialize repository with application context
            viewModel.initializeRepository(applicationContext)

            setupObservers()
            setupClickListeners()
            checkWorkStatus()

            // Load initial data
            viewModel.refreshData()

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupObservers() {
        viewModel.data.observe(this) { data ->
            binding.textViewData.text = data ?: "No data"
        }

        viewModel.lastUpdateTime.observe(this) { time ->
            binding.textViewLastUpdate.text = "Last Update: $time"
        }

        viewModel.isLoading.observe(this) { isLoading ->
            binding.progressBar.visibility = if (isLoading == true) android.view.View.VISIBLE else android.view.View.GONE
        }
    }

    private fun setupClickListeners() {
        binding.buttonOneTimeTask.setOnClickListener {
            scheduleOneTimeTask()
        }

        binding.buttonPeriodicTask.setOnClickListener {
            schedulePeriodicTask()
        }

        binding.buttonCancelTask.setOnClickListener {
            cancelAllTasks()
        }

        binding.buttonRefreshData.setOnClickListener {
            viewModel.refreshData()
        }
    }

    private fun scheduleOneTimeTask() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val workRequest = OneTimeWorkRequestBuilder<DataUpdateWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    10,
                    TimeUnit.SECONDS
                )
                .addTag("one_time_update")
                .build()

            workManager.enqueue(workRequest)

            Toast.makeText(this, "One-time task scheduled", Toast.LENGTH_SHORT).show()

            // Observe work status
            workManager.getWorkInfoByIdLiveData(workRequest.id)
                .observe(this) { workInfo ->
                    if (workInfo != null) {
                        updateWorkStatus(workInfo)
                    }
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Error scheduling task: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun schedulePeriodicTask() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<DataUpdateWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    10,
                    TimeUnit.SECONDS
                )
                .addTag("periodic_update")
                .build()

            workManager.enqueueUniquePeriodicWork(
                "periodic_data_update",
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )

            Toast.makeText(this, "Periodic task scheduled every 15 minutes", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error scheduling periodic task: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cancelAllTasks() {
        try {
            workManager.cancelAllWorkByTag("one_time_update")
            workManager.cancelUniqueWork("periodic_data_update")

            Toast.makeText(this, "All tasks cancelled", Toast.LENGTH_SHORT).show()
            binding.textViewWorkStatus.text = "Work Status: Cancelled"
        } catch (e: Exception) {
            Toast.makeText(this, "Error cancelling tasks: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkWorkStatus() {
        try {
            // Check periodic work status
            workManager.getWorkInfosForUniqueWorkLiveData("periodic_data_update")
                .observe(this) { workInfos ->
                    workInfos?.firstOrNull()?.let { workInfo ->
                        updateWorkStatus(workInfo)
                    }
                }
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun updateWorkStatus(workInfo: WorkInfo) {
        val status = when (workInfo.state) {
            WorkInfo.State.ENQUEUED -> "Enqueued"
            WorkInfo.State.RUNNING -> "Running"
            WorkInfo.State.SUCCEEDED -> "Succeeded"
            WorkInfo.State.FAILED -> "Failed"
            WorkInfo.State.BLOCKED -> "Blocked"
            WorkInfo.State.CANCELLED -> "Cancelled"
            else -> "Unknown"
        }

        binding.textViewWorkStatus.text = "Work Status: $status"

        // Show progress if available
        try {
            workInfo.progress.getString("PROGRESS")?.let { progress ->
                binding.textViewProgress.text = progress
                binding.progressBar.visibility = android.view.View.VISIBLE
            }
        } catch (e: Exception) {
            // Ignore
        }
    }
}