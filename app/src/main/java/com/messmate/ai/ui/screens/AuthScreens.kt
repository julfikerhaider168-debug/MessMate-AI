package com.messmate.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import com.messmate.ai.ui.AppUiState
import com.messmate.ai.ui.AppViewModel

@Composable
fun AuthScreen(state: AppUiState, vm: AppViewModel) {
    var createMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(76.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("M", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary) }
            }
            Text("MessMate AI", style = MaterialTheme.typography.headlineLarge)
            Text("A calmer way to manage your mess", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (createMode) "Create your account" else "Welcome back", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email address") },
                        leadingIcon = { Icon(Icons.Default.Mail, null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
                    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") },
                        leadingIcon = { Icon(Icons.Default.Lock, null) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Button(onClick = { if (createMode) vm.register(email, password) else vm.signIn(email, password) },
                        Modifier.fillMaxWidth(), enabled = !state.working && email.isNotBlank() && password.length >= 6) {
                        if (state.working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (createMode) "Create account" else "Sign in")
                    }
                    OutlinedButton(onClick = { vm.googleSignIn(context) }, Modifier.fillMaxWidth(), enabled = !state.working) {
                        Text("Continue with Google")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { createMode = !createMode }) { Text(if (createMode) "I already have an account" else "Create account") }
                        TextButton(onClick = { if (email.isNotBlank()) vm.resetPassword(email) }) { Text("Forgot password?") }
                    }
                }
            }
            Text("Your mess records, together in one place.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ProfileScreen(state: AppUiState, vm: AppViewModel) {
    var name by remember(state.authUser?.uid) { mutableStateOf(state.authUser?.displayName.orEmpty()) }
    var phone by remember { mutableStateOf("") }
    var email by remember(state.authUser?.uid) { mutableStateOf(state.authUser?.email.orEmpty()) }
    var memberId by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val available = state.members.filter { it.uid.isBlank() || it.uid == state.authUser?.uid }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Complete your profile", style = MaterialTheme.typography.headlineMedium)
        Text("Choose your existing mess member entry. Your account will be connected to that member.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val photo = state.authUser?.photoUrl?.toString().orEmpty()
        if (photo.isNotBlank() && !state.lowPerformanceMode) AsyncImage(model = photo, contentDescription = "Profile picture preview",
            modifier = Modifier.size(72.dp).clip(CircleShape))
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Full name") }, leadingIcon = { Icon(Icons.Default.Person, null) }, singleLine = true)
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Phone number") }, leadingIcon = { Icon(Icons.Default.Phone, null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email address") }, leadingIcon = { Icon(Icons.Default.Mail, null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
        Box {
            OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) {
                Text(available.firstOrNull { it.id == memberId }?.name ?: "Select your member")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                available.sortedBy { it.order }.forEach { member ->
                    DropdownMenuItem(text = { Text(member.name) }, onClick = { memberId = member.id; expanded = false })
                }
            }
        }
        Text("Email: ${state.authUser?.email ?: "Not available"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { vm.completeProfile(memberId, name, phone, email) }, Modifier.fillMaxWidth(),
            enabled = !state.working && name.isNotBlank() && phone.isNotBlank() && email.contains("@") && memberId.isNotBlank()) {
            if (state.working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save profile")
        }
        TextButton(onClick = { vm.signOut() }, Modifier.align(Alignment.CenterHorizontally)) { Text("Sign out") }
    }
}
