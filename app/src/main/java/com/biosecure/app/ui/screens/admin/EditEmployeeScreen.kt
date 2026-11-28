package com.biosecure.app.ui.screens.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.biosecure.app.data.model.Sede
import com.biosecure.app.data.model.User
import com.biosecure.app.ui.theme.White
import com.biosecure.app.ui.viewmodel.BioSecureViewModel
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEmployeeScreen(
    navController: NavController,
    userId: String,
    viewModel: BioSecureViewModel? = null
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val users by (viewModel?.users ?: MutableStateFlow(emptyList<User>())).collectAsState()
    val isSaving by (viewModel?.isLoading ?: MutableStateFlow(false)).collectAsState()
    val lastUpdatedUserId by (viewModel?.lastUpdatedUserId ?: MutableStateFlow<String?>(null)).collectAsState()
    val sedes by (viewModel?.sedes ?: MutableStateFlow(emptyList<Sede>())).collectAsState()
    val currentCompanyId by (viewModel?.currentCompanyId ?: MutableStateFlow("")).collectAsState()

    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var cargo by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("") }
    var selectedSedeId by remember { mutableStateOf("") }
    var selectedShiftId by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var isInitialized by remember { mutableStateOf(false) }

    // Cargar sedes si aún no están disponibles
    LaunchedEffect(currentCompanyId) {
        if (currentCompanyId.isNotEmpty() && sedes.isEmpty()) {
            viewModel?.loadCompanyConfig(currentCompanyId)
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            // El URI content:// no es persistente: el viewModel lo sube y guarda
            // en Mongo; la URL resultante se refleja desde users.
            viewModel?.updateUserPhoto(userId, it.toString())
        }
    }

    LaunchedEffect(users, userId) {
        if (!isInitialized && users.isNotEmpty()) {
            val user = users.find { it.uid == userId }
            if (user != null) {
                firstName = user.firstName
                lastName = user.lastName
                email = user.email
                cargo = user.cargo
                department = user.department
                selectedSedeId = user.sedeId
                selectedShiftId = user.shiftId
                photoUrl = user.image
                isInitialized = true
            }
        }
    }

    LaunchedEffect(users.firstOrNull { it.uid == userId }?.image) {
        users.firstOrNull { it.uid == userId }?.let { photoUrl = it.image }
    }

    LaunchedEffect(lastUpdatedUserId) {
        if (lastUpdatedUserId == userId) {
            viewModel?.clearLastUpdatedUserId()
            navController.navigateUp()
        }
    }

    val isFormValid = firstName.isNotBlank() && lastName.isNotBlank() && email.isNotBlank()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Editar Empleado",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable { photoLauncher.launch("image/*") },
                contentAlignment = Alignment.Center
            ) {
                if (photoUrl.isNotEmpty()) {
                    Image(
                        painter = rememberAsyncImagePainter(photoUrl),
                        contentDescription = "Foto del empleado",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(text = "👤", fontSize = 56.sp)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Datos del empleado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.align(Alignment.Start)
            )

            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text("Nombre") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text("Apellido") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = cargo,
                onValueChange = { cargo = it },
                label = { Text("Cargo") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = department,
                onValueChange = { department = it },
                label = { Text("Departamento") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                singleLine = true
            )

            // Selector de sede
            var sedeExpanded by remember { mutableStateOf(false) }
            val selectedSedeName = sedes.firstOrNull { it.id == selectedSedeId }?.nombre
                ?: if (selectedSedeId.isBlank()) "Sin sede asignada" else selectedSedeId

            ExposedDropdownMenuBox(
                expanded = sedeExpanded,
                onExpandedChange = { sedeExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedSedeName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Sede") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sedeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                ExposedDropdownMenu(
                    expanded = sedeExpanded,
                    onDismissRequest = { sedeExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Sin sede asignada") },
                        onClick = { selectedSedeId = ""; sedeExpanded = false }
                    )
                    sedes.filter { it.activa }.forEach { sede ->
                        DropdownMenuItem(
                            text = { Text(sede.nombre) },
                            onClick = { selectedSedeId = sede.id; sedeExpanded = false }
                        )
                    }
                }
            }

            // Selector de turno
            var shiftExpanded by remember { mutableStateOf(false) }
            val selectedShiftName = viewModel?.shifts?.value?.firstOrNull { it.id == selectedShiftId }?.name
                ?: if (selectedShiftId.isBlank()) "Sin turno asignado" else selectedShiftId

            ExposedDropdownMenuBox(
                expanded = shiftExpanded,
                onExpandedChange = { shiftExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedShiftName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Turno") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = shiftExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                ExposedDropdownMenu(
                    expanded = shiftExpanded,
                    onDismissRequest = { shiftExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Sin turno asignado") },
                        onClick = { selectedShiftId = ""; shiftExpanded = false }
                    )
                    (viewModel?.shifts?.value ?: emptyList()).forEach { shift ->
                        DropdownMenuItem(
                            text = { Text("${shift.name} (${shift.startTime}–${shift.endTime})") },
                            onClick = { selectedShiftId = shift.id; shiftExpanded = false }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    viewModel?.updateEmployee(
                        userId,
                        firstName.trim(),
                        lastName.trim(),
                        email.trim(),
                        cargo.trim(),
                        department.trim(),
                        selectedSedeId,
                        selectedShiftId
                    )
                },
                enabled = isFormValid && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                )
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Guardar cambios",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
