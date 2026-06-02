package com.spendid.app.ui.activities

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.spendid.app.data.model.Category
import com.spendid.app.data.repository.CategoryRepository
import com.spendid.app.data.database.DatabaseHelper
import com.spendid.app.data.repository.ExpenseRepository
import com.spendid.app.R
import com.spendid.app.util.NotificationReceiver
import com.spendid.app.util.ReceiptImageStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AddExpenseActivity : AppCompatActivity() {

    private lateinit var etAmount: TextInputEditText
    private lateinit var etDescription: TextInputEditText
    private lateinit var spinnerCategory: Spinner
    private lateinit var btnDate: MaterialButton
    private lateinit var btnTime: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var btnBack: MaterialButton
    private lateinit var btnAddCategory: MaterialButton
    private lateinit var btnAttachReceipt: MaterialButton
    private lateinit var ivReceiptPreview: ImageView

    private var selectedCategoryId: Int = 1
    private var selectedDate: String = ""
    private var selectedTime: String = ""

    private var pendingImageUri: Uri? = null
    private var cameraTempUri: Uri? = null

    private val repository by lazy { ExpenseRepository(DatabaseHelper.getInstance(this), this) }
    private val categoryRepository by lazy { CategoryRepository(DatabaseHelper.getInstance(this), this) }
    private var categories: List<Category> = listOf()

    // FIXED: Use US locale for database storage format
    private val dbDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dbTimeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val displayDateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    private val displayTimeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                pendingImageUri = it
                ivReceiptPreview.setImageURI(it)
                ivReceiptPreview.visibility = View.VISIBLE
                Toast.makeText(this, "Image selected. It will be saved with the expense.", Toast.LENGTH_SHORT).show()
            }
        }

    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
            if (success) {
                cameraTempUri?.let {
                    pendingImageUri = it
                    ivReceiptPreview.setImageURI(it)
                    ivReceiptPreview.visibility = View.VISIBLE
                    Toast.makeText(this, "Photo captured. It will be saved with the expense.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Photo capture failed", Toast.LENGTH_SHORT).show()
            }
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchCamera()
            else Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_expense)

        etAmount = findViewById(R.id.etAmount)
        etDescription = findViewById(R.id.etDescription)
        spinnerCategory = findViewById(R.id.spinnerCategory)
        btnDate = findViewById(R.id.btnDate)
        btnTime = findViewById(R.id.btnTime)
        btnSave = findViewById(R.id.btnSave)
        btnBack = findViewById(R.id.btnBack)
        btnAddCategory = findViewById(R.id.btnAddCategory)
        btnAttachReceipt = findViewById(R.id.btnAttachReceipt)
        ivReceiptPreview = findViewById(R.id.ivReceiptPreview)

        loadCategories()
        setDefaultDateTime()
        setupDatePicker()
        setupTimePicker()
        setupSaveButton()
        setupBackButton()
        setupAddCategoryButton()
        setupReceiptButton()
    }

    private fun setupReceiptButton() {
        btnAttachReceipt.setOnClickListener { showImageSourceDialog() }
    }

    private fun showImageSourceDialog() {
        val options = arrayOf("Take Photo", "Choose from Gallery", "Remove Photo")
        AlertDialog.Builder(this)
            .setTitle("Attach Receipt")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> checkCameraPermissionAndLaunch()
                    1 -> galleryLauncher.launch("image/*")
                    2 -> {
                        pendingImageUri = null
                        ivReceiptPreview.setImageURI(null)
                        ivReceiptPreview.visibility = View.GONE
                        Toast.makeText(this, "Image removed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun checkCameraPermissionAndLaunch() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED -> launchCamera()
            else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val photoFile = File.createTempFile(
            "receipt_${System.currentTimeMillis()}", ".jpg", cacheDir
        )
        val uri = FileProvider.getUriForFile(this, "${packageName}.provider", photoFile)
        cameraTempUri = uri
        cameraLauncher.launch(uri)
    }

    private fun loadCategories() {
        categories = categoryRepository.getAllCategories()

        val adapter = object : ArrayAdapter<Category>(
            this, android.R.layout.simple_spinner_item, categories
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: layoutInflater.inflate(
                    android.R.layout.simple_spinner_item, parent, false
                )
                (view as TextView).text = "${getItem(position)?.icon} ${getItem(position)?.name}"
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: layoutInflater.inflate(
                    android.R.layout.simple_spinner_dropdown_item, parent, false
                )
                (view as TextView).text = "${getItem(position)?.icon} ${getItem(position)?.name}"
                return view
            }
        }

        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCategory.adapter = adapter

        spinnerCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                selectedCategoryId = categories[position].categoryId
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun setupAddCategoryButton() {
        btnAddCategory.setOnClickListener { showAddCategoryDialog() }
    }

    private fun showAddCategoryDialog() {
        val input = EditText(this).apply { hint = "Enter category name" }
        AlertDialog.Builder(this)
            .setTitle("Add New Category")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val result = categoryRepository.insertCategory(name)
                    if (result != -1L) {
                        Toast.makeText(this, "Category added", Toast.LENGTH_SHORT).show()
                        loadCategories()
                    } else {
                        Toast.makeText(this, "Category already exists", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setDefaultDateTime() {
        val calendar = Calendar.getInstance()
        // FIXED: Use US locale for database storage
        selectedDate = dbDateFormat.format(calendar.time)
        selectedTime = dbTimeFormat.format(calendar.time)
        btnDate.text = displayDateFormat.format(calendar.time)
        btnTime.text = selectedTime
    }

    private fun setupDatePicker() {
        btnDate.setOnClickListener {
            val c = Calendar.getInstance()
            DatePickerDialog(this, { _, year, month, day ->
                val cal = Calendar.getInstance().apply { set(year, month, day) }
                selectedDate = dbDateFormat.format(cal.time)
                btnDate.text = displayDateFormat.format(cal.time)
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
    }

    private fun setupTimePicker() {
        btnTime.setOnClickListener {
            val c = Calendar.getInstance()
            TimePickerDialog(this, { _, hour, minute ->
                val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }
                selectedTime = dbTimeFormat.format(cal.time)
                btnTime.text = displayTimeFormat.format(cal.time)
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
        }
    }

    private fun setupSaveButton() {
        btnSave.setOnClickListener {
            val amount = etAmount.text.toString().trim().toDoubleOrNull()
            val description = etDescription.text.toString().trim()

            if (amount == null || amount <= 0.0) {
                Toast.makeText(this, "Please enter a valid amount", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (description.isEmpty()) {
                Toast.makeText(this, "Please enter a description", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            fun saveWithPath(persistedPath: String?) {
                val result = repository.insertExpense(
                    amount, description, selectedCategoryId,
                    selectedDate, selectedTime, persistedPath
                )
                if (result > 0) {
                    Toast.makeText(this, "Expense saved successfully", Toast.LENGTH_SHORT).show()
                    onExpenseSaved()
                    finish()
                } else {
                    Toast.makeText(this, "Failed to save expense", Toast.LENGTH_SHORT).show()
                }
            }

            if (pendingImageUri != null) {
                ReceiptImageStore.persistAndUpload(this, pendingImageUri!!) { path ->
                    saveWithPath(path)
                }
            } else {
                saveWithPath(null)
            }
        }
    }

    private fun setupBackButton() {
        btnBack.setOnClickListener { finish() }
    }

    private fun onExpenseSaved() {
        Log.d("NOTIFICATION_DEBUG", "Expense saved, triggering budget check...")
        if (!hasNotificationPermission()) {
            Log.d("NOTIFICATION_DEBUG", "Skipping budget check — POST_NOTIFICATIONS not granted")
            return
        }
        val intent = Intent(this, NotificationReceiver::class.java).apply { action = "BUDGET_CHECK" }
        sendBroadcast(intent)
        Log.d("NOTIFICATION_DEBUG", "Budget check broadcast sent")
    }

    private fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
}