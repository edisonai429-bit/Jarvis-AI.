package com.jarvis

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.jarvis.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var apiKey: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Read OpenAI API key from local.properties file safely
        apiKey = readApiKeyFromLocalProperties()
        
        if (apiKey != null) {
            // API key successfully loaded
            binding.textView.text = "API Key loaded successfully"
        } else {
            // Handle missing API key
            binding.textView.text = "Error: API key not found in local.properties"
        }

        // When user clicks Send, read input, call handleCommand(), display OpenAI response
        binding.sendButton.setOnClickListener {
            val userInput = binding.inputEditText.text.toString().trim()
            
            if (userInput.isEmpty()) {
                binding.responseTextView.text = "Please enter a command"
                return@setOnClickListener
            }

            if (apiKey == null) {
                binding.responseTextView.text = "Error: API key not available"
                return@setOnClickListener
            }

            binding.responseTextView.text = "Processing..."
            binding.sendButton.isEnabled = false

            GlobalScope.launch {
                try {
                    val response = handleCommand(userInput, apiKey!!)
                    withContext(Dispatchers.Main) {
                        binding.responseTextView.text = response
                        binding.inputEditText.text.clear()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        binding.responseTextView.text = "Error: ${e.message}"
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        binding.sendButton.isEnabled = true
                    }
                }
            }
        }
    }

    /**
     * Safely reads the OpenAI API key from local.properties file.
     * Returns null if the file doesn't exist or the key is not found.
     */
    private fun readApiKeyFromLocalProperties(): String? {
        return try {
            val localPropertiesFile = File(filesDir.parentFile?.parentFile?.parentFile, "local.properties")
            
            if (!localPropertiesFile.exists()) {
                return null
            }

            val properties = Properties()
            localPropertiesFile.inputStream().use { input ->
                properties.load(input)
            }

            properties.getProperty("OPENAI_API_KEY")?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Handles the user command by sending it to OpenAI API and returning the response.
     * @param command The user input command
     * @param apiKey The OpenAI API key
     * @return The response from OpenAI API
     */
    private suspend fun handleCommand(command: String, apiKey: String): String {
        return withContext(Dispatchers.Default) {
            try {
                val client = okhttp3.OkHttpClient()
                val requestBody = """
                    {
                        "model": "gpt-3.5-turbo",
                        "messages": [
                            {
                                "role": "user",
                                "content": "$command"
                            }
                        ],
                        "max_tokens": 150
                    }
                """.trimIndent()

                val request = okhttp3.Request.Builder()
                    .url("https://api.openai.com/v1/chat/completions")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(okhttp3.RequestBody.create(okhttp3.MediaType.parse("application/json"), requestBody))
                    .build()

                val response = client.newCall(request).execute()
                
                if (response.isSuccessful) {
                    val responseBody = response.body?.string() ?: "No response"
                    // Parse JSON and extract message content
                    parseOpenAIResponse(responseBody)
                } else {
                    "Error: ${response.code} - ${response.message}"
                }
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
        }
    }

    /**
     * Parses the OpenAI API response and extracts the message content.
     */
    private fun parseOpenAIResponse(responseJson: String): String {
        return try {
            // Simple JSON parsing - extract content between "content": " and the next "
            val pattern = """"content"\s*:\s*"([^"]+(?:\\.[^"]*)*)\"""".toRegex()
            val matchResult = pattern.find(responseJson)
            matchResult?.groupValues?.getOrNull(1) ?: "Could not parse response"
        } catch (e: Exception) {
            "Error parsing response: ${e.message}"
        }
    }
}
