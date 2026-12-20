package com.example.whatsAppClone.profile

import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.tasks.await
import com.google.firebase.database.FirebaseDatabase
import com.example.whatsAppClone.dependency.PhoneAuthUser
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.rememberAsyncImagePainter
import com.example.whatsAppClone.R
import com.example.whatsAppClone.navigation.Routes
import com.example.whatsAppClone.viewmodels.PhoneAuthViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun UserProfileScreen(
    navHostController: NavHostController,
    phoneAuthViewModel: PhoneAuthViewModel = hiltViewModel()
) {
    var name by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var profileImageUri by remember { mutableStateOf<Uri?>(null) }
    var bitmapImage by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }

    val isSaveSuccessful by phoneAuthViewModel.isSaveSuccessful

    val firebaseAuth = Firebase.auth
    val phoneNumber = firebaseAuth.currentUser?.phoneNumber ?: ""
    val userId = firebaseAuth.currentUser?.uid ?: ""
    val context = LocalContext.current

    var loaded by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var oldPhoto by remember { mutableStateOf<String?>(null) }
    var oldBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(userId, attempt) {
        failed = false
        try {
            require(userId.isNotBlank())
            val profile = FirebaseDatabase.getInstance().getReference("users").child(userId)
                .get().await().getValue(PhoneAuthUser::class.java)
            name = profile?.name.orEmpty()
            status = profile?.status.orEmpty()
            oldPhoto = profile?.profileImage
            oldBitmap = oldPhoto?.let {
                runCatching {
                    val bytes = android.util.Base64.decode(it, android.util.Base64.DEFAULT)
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            loaded = true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { failed = true }
    }

    LaunchedEffect(isSaveSuccessful, isSaving) {
        if (isSaving && isSaveSuccessful) {
            navHostController.navigate(Routes.HomeScreen) {
                popUpTo(0) {
                    inclusive = true
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        phoneAuthViewModel.saveErrorEvent.collect { message ->
            isSaving = false
            saveError = true
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val imagePickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        profileImageUri = uri
        uri?.let {
            bitmapImage = if (Build.VERSION.SDK_INT < 28) {
                @Suppress("DEPRECATION")
                android.provider.MediaStore.Images.Media.getBitmap(
                    context.contentResolver,
                    it
                )
            } else {
                ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(
                        context.contentResolver,
                        it
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Your profile", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))
        if (!loaded) {
            if (failed) {
                Text("Could not load your profile.")
                TextButton(onClick = { attempt++ }) { Text("Try again") }
            } else CircularProgressIndicator()
            return@Column
        }
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .clickable { imagePickLauncher.launch("image/*") }
        ) {
            when {
                bitmapImage != null -> Image(
                    bitmap = bitmapImage!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                profileImageUri != null -> Image(
                    painter = rememberAsyncImagePainter(
                        profileImageUri
                    ),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                oldBitmap != null -> Image(oldBitmap!!.asImageBitmap(), "Current photo",
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else -> Image(
                    painter = painterResource(R.drawable.img),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row {
            TextButton(onClick = { imagePickLauncher.launch("image/*") }) { Text("Change photo") }
            if (oldPhoto != null || bitmapImage != null) TextButton(onClick = {
                oldPhoto = null
                oldBitmap = null
                bitmapImage = null
                profileImageUri = null
            }) { Text("Remove photo") }
        }
        Text(text = phoneNumber)
        Spacer(modifier = Modifier.height(16.dp))
        TextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                unfocusedContainerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,

            )
        )
        Spacer(modifier = Modifier.height(16.dp))
        TextField(
            value = status,
            onValueChange = { status = it },
            label = { Text("Status") },
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                unfocusedContainerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,

            )
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Available", "Studying", "At work", "Busy", "Away").forEach { option ->
                FilterChip(selected = status == option, onClick = { status = option }, label = { Text(option) })
            }
        }
        Text("Your profile is visible to signed-in users.", style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                isSaving = true
                saveError = false
                phoneAuthViewModel.saveUserProfile(
                    userId,
                    name,
                    status,
                    bitmapImage,
                    oldPhoto
                )
            },
            enabled = !isSaving && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save")
        }

        if (isSaving && !isSaveSuccessful) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator()
        }
    }
}