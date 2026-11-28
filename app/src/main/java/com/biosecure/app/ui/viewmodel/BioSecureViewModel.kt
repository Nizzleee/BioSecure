package com.biosecure.app.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.biosecure.app.data.model.Attendance
import com.biosecure.app.data.model.AttendanceStatus
import com.biosecure.app.data.model.Company
import com.biosecure.app.data.model.ConfirmationData
import com.biosecure.app.data.model.CompanyRequest
import com.biosecure.app.data.model.CreateUserRequest
import com.biosecure.app.data.model.ScanType
import com.biosecure.app.data.model.Sede
import com.biosecure.app.data.model.UpdateUserRequest
import com.biosecure.app.data.model.User
import com.biosecure.app.data.network.AttendanceRequest
import com.biosecure.app.data.repository.AttendanceRepository
import com.biosecure.app.data.repository.AuthRepository
import com.biosecure.app.data.repository.SessionCheck
import com.biosecure.app.data.repository.FunctionsRepository
import com.biosecure.app.data.prefs.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardUiState(
    val totalAttendances: Int = 0,
    val punctualCount: Int = 0,
    val lateCount: Int = 0,
    val absenceCount: Int = 0,
    val punctualityRate: Float = 0f,
    val weeklyData: List<Float> = emptyList(),
    val recentWarnings: List<Attendance> = emptyList(),
    val isLoading: Boolean = false
)

class BioSecureViewModel(
    val authRepository: AuthRepository,
    val attendanceRepository: AttendanceRepository,
    val functionsRepository: FunctionsRepository,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    val isDarkMode: StateFlow<Boolean?> = themePreferences.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setDarkMode(enabled) }
    }

    val currentLanguage: StateFlow<String> = themePreferences.language
        .stateIn(viewModelScope, SharingStarted.Eagerly, "es")

    fun setLanguage(lang: String) {
        viewModelScope.launch { themePreferences.setLanguage(lang) }
    }

    val notificationsEnabled: StateFlow<Boolean> = themePreferences.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setNotificationsEnabled(enabled) }
    }

    val geminiApiKey: StateFlow<String> = themePreferences.geminiApiKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun setGeminiApiKey(key: String) {
        viewModelScope.launch { themePreferences.setGeminiApiKey(key) }
    }

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _currentRole = MutableStateFlow("employee")
    val currentRole: StateFlow<String> = _currentRole.asStateFlow()

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private val _attendances = MutableStateFlow<List<Attendance>>(emptyList())
    val attendances: StateFlow<List<Attendance>> = _attendances.asStateFlow()

    private val _lastAttendance = MutableStateFlow<AttendanceRequest?>(null)
    val lastAttendance: StateFlow<AttendanceRequest?> = _lastAttendance.asStateFlow()

    private val _currentUserName = MutableStateFlow("")
    val currentUserName: StateFlow<String> = _currentUserName.asStateFlow()

    private val _currentUserUid = MutableStateFlow<String?>(null)
    val currentUserUid: StateFlow<String?> = _currentUserUid.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authSuccess = MutableStateFlow<String?>(null)
    val authSuccess: StateFlow<String?> = _authSuccess.asStateFlow()

    private val _lastCreatedUser = MutableStateFlow<User?>(null)
    val lastCreatedUser: StateFlow<User?> = _lastCreatedUser.asStateFlow()

    private val _lastUpdatedUserId = MutableStateFlow<String?>(null)
    val lastUpdatedUserId: StateFlow<String?> = _lastUpdatedUserId.asStateFlow()

    private val _lastConfirmation = MutableStateFlow<ConfirmationData?>(null)
    val lastConfirmation: StateFlow<ConfirmationData?> = _lastConfirmation.asStateFlow()

    private val _firestoreEmployees = MutableStateFlow<List<Map<String, Any>>>(emptyList())
    val firestoreEmployees: StateFlow<List<Map<String, Any>>> = _firestoreEmployees.asStateFlow()

    private val _dashboardState = MutableStateFlow(DashboardUiState())
    val dashboardState: StateFlow<DashboardUiState> = _dashboardState.asStateFlow()

    private val _selectedSedeId = MutableStateFlow<String?>(null)
    val selectedSedeId: StateFlow<String?> = _selectedSedeId.asStateFlow()

    fun setSelectedSede(sedeId: String?) {
        _selectedSedeId.value = sedeId
        observeDashboard()
    }

    private val _companyConfig = MutableStateFlow<Company?>(null)
    val companyConfig: StateFlow<Company?> = _companyConfig.asStateFlow()

    private val _aiAnalysis = MutableStateFlow<String?>(null)
    val aiAnalysis: StateFlow<String?> = _aiAnalysis.asStateFlow()

    private val _shifts = MutableStateFlow<List<com.biosecure.app.data.model.Shift>>(emptyList())
    val shifts: StateFlow<List<com.biosecure.app.data.model.Shift>> = _shifts.asStateFlow()

    private val _sedes = MutableStateFlow<List<com.biosecure.app.data.model.Sede>>(emptyList())
    val sedes: StateFlow<List<com.biosecure.app.data.model.Sede>> = _sedes.asStateFlow()

    private var nextAttendanceId = 1

    fun setRole(role: String) {
        _currentRole.value = role
    }

    fun clearAuthSuccess() { _authSuccess.value = null }
    fun clearAuthError() { _authError.value = null }

    fun setAuthError(message: String) { _authError.value = message }
    fun setConfirmationData(data: ConfirmationData) { _lastConfirmation.value = data }

    fun observeDashboard() {
        val companyId = _currentCompanyId.value
        val filterSedeId = _selectedSedeId.value
        if (companyId.isEmpty()) return

        loadCompanyConfig(companyId)

        viewModelScope.launch {
            _dashboardState.value = _dashboardState.value.copy(isLoading = true)
            try {
                attendanceRepository.observeTodayAttendances(companyId).collectLatest { allAttendances ->
                    val filteredAttendances = if (filterSedeId == null) {
                        allAttendances
                    } else {
                        val companyEmployees = attendanceRepository.getEmployees()
                        val employeesInSede = companyEmployees
                            .filter { it["sedeId"] == filterSedeId }
                            .map { it["uid"] as String }
                        allAttendances.filter { it.userId in employeesInSede }
                    }

                    val total = filteredAttendances.size
                    val punctual = filteredAttendances.count { it.status == AttendanceStatus.PUNTUAL || it.status == AttendanceStatus.EXITOSO }
                    val late = filteredAttendances.count { it.status == AttendanceStatus.TARDANZA }
                    val absences = filteredAttendances.count { it.status == AttendanceStatus.INASISTENCIA }

                    val rate = if (total > 0) (punctual.toFloat() / total.toFloat()) * 100 else 0f
                    val simulatedWeekly = listOf(75f, 82f, 90f, rate, rate - 5, rate + 2, rate)

                    _dashboardState.value = DashboardUiState(
                        totalAttendances = total,
                        punctualCount = punctual,
                        lateCount = late,
                        absenceCount = absences,
                        punctualityRate = rate,
                        weeklyData = simulatedWeekly,
                        recentWarnings = filteredAttendances.filter { it.status == AttendanceStatus.TARDANZA || it.status == AttendanceStatus.FALLIDO },
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                val msg = e.message ?: ""
                if (msg.contains("index")) {
                    _error.value = "Error: Falta crear el índice para el Dashboard (companyId ASC, date ASC, checkIn DESC)"
                } else {
                    _error.value = "Error al cargar estadísticas del día"
                }
                _dashboardState.value = _dashboardState.value.copy(isLoading = false)
                e.printStackTrace()
            }
        }
    }

    fun loadUsers() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val employees = attendanceRepository.getEmployees()
                _users.value = employees.map { data ->
                    val fullName = data["name"] as? String ?: ""
                    val first = data["firstName"] as? String ?: fullName.split(" ").firstOrNull() ?: ""
                    val last = data["lastName"] as? String ?: fullName.split(" ").drop(1).joinToString(" ")

                    User(
                        uid = data["uid"] as? String ?: "",
                        firstName = first,
                        lastName = last,
                        email = data["email"] as? String ?: "",
                        cargo = data["cargo"] as? String ?: "",
                        department = data["department"] as? String ?: "",
                        role = data["role"] as? String ?: "employee",
                        isActive = data["isActive"] as? Boolean ?: true,
                        shiftId = data["shiftId"] as? String ?: "",
                        sedeId = data["sedeId"] as? String ?: "",
                        image = data["image"] as? String ?: ""
                    )
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al cargar usuarios"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private val _currentCompanyId = MutableStateFlow("")
    val currentCompanyId: StateFlow<String> = _currentCompanyId.asStateFlow()

    fun clearLastConfirmation() { _lastConfirmation.value = null }

    fun loadCompanyConfig(companyId: String) {
        viewModelScope.launch {
            val config = attendanceRepository.getCompanyConfig(companyId)
            _companyConfig.value = config
            _shifts.value = attendanceRepository.getShifts(companyId)
            _sedes.value = attendanceRepository.getSedes(companyId)
        }
    }

    fun clearError() { _error.value = null }

    fun saveSede(
        nombre: String,
        lat: Double,
        lng: Double,
        radio: Int,
        sedeId: String? = null,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        val companyId = _currentCompanyId.value
        if (companyId.isEmpty()) {
            val message = "No hay empresa activa. Cerrá sesión y volvé a ingresar."
            _error.value = message
            Log.e("BioSecure", "saveSede: $message")
            onResult?.invoke(false)
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            val sede = Sede(
                id = sedeId.orEmpty(),
                nombre = nombre,
                lat = lat,
                lng = lng,
                radioMetros = radio
            )
            attendanceRepository.saveSede(companyId, sede)
                .onSuccess {
                    _sedes.value = attendanceRepository.getSedes(companyId)
                    onResult?.invoke(true)
                }
                .onFailure { error ->
                    val message = error.message ?: "Error al guardar la sede"
                    _error.value = message
                    Log.e("BioSecure", "saveSede: $message")
                    onResult?.invoke(false)
                }
            _isLoading.value = false
        }
    }

    fun assignSedeToEmployee(uid: String, sedeId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = attendanceRepository.assignSedeToEmployee(uid, sedeId)
            if (success) {
                _users.value = _users.value.map {
                    if (it.uid == uid) it.copy(sedeId = sedeId) else it
                }
            } else {
                _error.value = "Error al asignar sede"
            }
            _isLoading.value = false
        }
    }

    fun saveShift(name: String, startTime: String, toleranceMin: Int, endTime: String, shiftId: String = "") {
        val companyId = _currentCompanyId.value
        if (companyId.isEmpty()) return

        viewModelScope.launch {
            _isLoading.value = true
            val shift = com.biosecure.app.data.model.Shift(id = shiftId, name = name, startTime = startTime, toleranceMin = toleranceMin, endTime = endTime)
            val success = attendanceRepository.saveShift(companyId, shift)
            if (success) {
                _shifts.value = attendanceRepository.getShifts(companyId)
            } else {
                _error.value = "Error al guardar el turno"
            }
            _isLoading.value = false
        }
    }

    fun saveShifts(companyId: String, shifts: List<com.biosecure.app.data.model.Shift>) {
        viewModelScope.launch {
            _isLoading.value = true
            val ok = attendanceRepository.replaceShifts(companyId, shifts)
            _shifts.value = attendanceRepository.getShifts(companyId)
            if (!ok) _error.value = "Error al guardar los horarios"
            _isLoading.value = false
        }
    }

    fun assignShiftToEmployee(uid: String, shiftId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = attendanceRepository.assignShiftToEmployee(uid, shiftId)
            if (success) {
                _users.value = _users.value.map {
                    if (it.uid == uid) it.copy(shiftId = shiftId) else it
                }
            } else {
                _error.value = "Error al asignar turno"
            }
            _isLoading.value = false
        }
    }

    fun updateUserPhoto(uid: String, uriString: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val uri = android.net.Uri.parse(uriString)
            val downloadUrl = attendanceRepository.uploadUserPhoto(uid, uri)
            if (downloadUrl != null) {
                val success = attendanceRepository.updateUserPhoto(uid, downloadUrl)
                if (success) {
                    if (_currentUserUid.value == uid) {
                        _currentUser.value = _currentUser.value?.copy(image = downloadUrl)
                    }
                    _users.value = _users.value.map {
                        if (it.uid == uid) it.copy(image = downloadUrl) else it
                    }
                } else {
                    _error.value = "Error al actualizar la base de datos con la nueva imagen"
                }
            } else {
                _error.value = "Error al subir la imagen al servidor"
            }
            _isLoading.value = false
        }
    }

    fun updateCompanySchedule(horaEntrada: String, toleranciaMin: Int) {
        val companyId = _currentCompanyId.value
        if (companyId.isEmpty()) return

        viewModelScope.launch {
            _isLoading.value = true
            val success = attendanceRepository.updateCompanyConfig(companyId, horaEntrada, toleranciaMin)
            if (success) {
                _companyConfig.value = _companyConfig.value?.copy(
                    horaEntrada = horaEntrada,
                    toleranciaMin = toleranciaMin
                ) ?: Company(id = companyId, horaEntrada = horaEntrada, toleranciaMin = toleranciaMin)
            } else {
                _error.value = "Error al actualizar el horario"
            }
            _isLoading.value = false
        }
    }

    /** Devuelve false sólo si el backend confirma que el token ya no es válido. */
    suspend fun refreshSession(): Boolean {
        _isLoading.value = true
        return try {
            when (val check = authRepository.checkSession()) {
                is SessionCheck.Valid -> {
                    val result = check.user
                    _currentUserName.value = result.name
                    _currentUserUid.value = result.user.uid
                    _currentCompanyId.value = result.companyId
                    _currentRole.value = result.role

                    _currentUser.value = User(
                        uid = result.user.uid,
                        firstName = result.name.split(" ").firstOrNull() ?: "",
                        lastName = result.name.split(" ").lastOrNull() ?: "",
                        email = result.user.email ?: "",
                        role = result.role,
                        companyId = result.companyId,
                        image = result.image
                    )
                    loadCompanyConfig(result.companyId)
                    true
                }
                SessionCheck.Invalid -> {
                    authRepository.logout()
                    _error.value = "Sesión expirada. Inicia sesión nuevamente."
                    false
                }
                SessionCheck.Unreachable -> {
                    // Sin red (datos móviles, WiFi con filtros, servidor caído):
                    // se sigue con los datos guardados en el teléfono en vez de
                    // cerrar la sesión y obligar a loguearse otra vez.
                    val uid = authRepository.currentUser?.uid
                    val role = authRepository.currentUser?.role ?: "employee"
                    val name = authRepository.currentName
                    _currentUserName.value = name
                    _currentUserUid.value = uid
                    _currentCompanyId.value = authRepository.currentCompanyId
                    _currentRole.value = role
                    _currentUser.value = User(
                        uid = uid ?: "",
                        firstName = name.split(" ").firstOrNull() ?: "",
                        lastName = name.split(" ").lastOrNull() ?: "",
                        email = authRepository.currentUser?.email ?: "",
                        role = role,
                        companyId = authRepository.currentCompanyId,
                        image = ""
                    )
                    true
                }
            }
        } finally {
            _isLoading.value = false
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            try {
                val result = authRepository.loginWithRole(email.trim(), password.trim()).getOrThrow()
                _currentUserName.value = result.name
                _currentUserUid.value = result.user.uid
                _currentCompanyId.value = result.companyId
                _currentRole.value = result.role
                _authSuccess.value = result.role

                _currentUser.value = User(
                    uid = result.user.uid,
                    firstName = result.name.split(" ").firstOrNull() ?: "",
                    lastName = result.name.split(" ").lastOrNull() ?: "",
                    email = result.user.email ?: "",
                    role = result.role,
                    companyId = result.companyId,
                    image = result.image
                )
            } catch (e: Exception) {
                _authError.value = e.message ?: "Error de autenticación"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loginAsAdmin(email: String, password: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            authRepository.loginWithRole(email, password)
                .onSuccess { result ->
                    if (result.role == "admin") {
                        _currentUserName.value = result.name
                        _currentUserUid.value = result.user.uid
                        _currentCompanyId.value = result.companyId
                        _currentRole.value = "admin"
                        _authSuccess.value = "admin"

                        _currentUser.value = User(
                            uid = result.user.uid,
                            firstName = result.name.split(" ").firstOrNull() ?: "",
                            lastName = result.name.split(" ").lastOrNull() ?: "",
                            email = result.user.email ?: "",
                            role = "admin",
                            companyId = result.companyId,
                            image = result.image
                        )
                    } else {
                        authRepository.logout()
                        _authError.value = "No tienes permisos de administrador"
                    }
                }
                .onFailure { _authError.value = it.message ?: "Credenciales incorrectas" }
            _isLoading.value = false
        }
    }

    fun loginAsEmployee(email: String, password: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            authRepository.loginWithRole(email, password)
                .onSuccess { result ->
                    if (result.role == "employee") {
                        _currentUserName.value = result.name
                        _currentUserUid.value = result.user.uid
                        _currentCompanyId.value = result.companyId
                        _currentRole.value = "employee"
                        _authSuccess.value = "employee"

                        _currentUser.value = User(
                            uid = result.user.uid,
                            firstName = result.name.split(" ").firstOrNull() ?: "",
                            lastName = result.name.split(" ").lastOrNull() ?: "",
                            email = result.user.email ?: "",
                            role = "employee",
                            companyId = result.companyId,
                            image = result.image
                        )
                    } else {
                        authRepository.logout()
                        _authError.value = "No tienes permisos de empleado"
                    }
                }
                .onFailure { _authError.value = it.message ?: "Credenciales incorrectas" }
            _isLoading.value = false
        }
    }

    fun loginWithGoogle(idToken: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            try {
                val result = authRepository.loginWithGoogle(idToken).getOrThrow()
                _currentUserName.value = result.name
                _currentUserUid.value = result.user.uid
                _currentCompanyId.value = result.companyId
                _currentRole.value = result.role
                _authSuccess.value = result.role

                _currentUser.value = User(
                    uid = result.user.uid,
                    firstName = result.name.split(" ").firstOrNull() ?: "",
                    lastName = result.name.split(" ").lastOrNull() ?: "",
                    email = result.user.email ?: "",
                    role = result.role,
                    companyId = result.companyId,
                    image = result.image
                )
            } catch (e: Exception) {
                _authError.value = e.message ?: "Error al iniciar con Google"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private val _qrToken = MutableStateFlow<String?>(null)
    val qrToken: StateFlow<String?> = _qrToken.asStateFlow()

    suspend fun issueCheckInToken(): Result<String> {
        return functionsRepository.issueCheckInToken().onSuccess {
            _qrToken.value = it
        }
    }

    fun registerAttendance(
        qrToken: String, lat: Double, lng: Double,
        accuracy: Double = 50.0, tipo: String? = null,
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val currentSedeId = _selectedSedeId.value

            functionsRepository.registerAttendance(qrToken, lat, lng, currentSedeId, accuracy, tipo)
                .onSuccess { resultData ->
                    _authSuccess.value = "Asistencia registrada: ${resultData["status"]}"

                    _lastConfirmation.value = ConfirmationData(
                        userName = resultData["userName"] as? String ?: "Empleado",
                        checkIn = resultData["checkIn"] as? String ?: SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()),
                        date = resultData["date"] as? String ?: SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()),
                        scanType = (resultData["scanType"] as? String)?.uppercase()
                            ?.takeIf { it in ScanType.values().map { s -> s.name } }
                            ?: if (qrToken == _currentUserUid.value && tipo == "FACIAL") ScanType.FACIAL.name else ScanType.QR.name,
                        status = resultData["status"] as? String ?: "TARDANZA"
                    )
                    onResult(true, null)
                }
                .onFailure { error ->
                    // El backend ya devuelve el motivo exacto (error/code); no reintentamos
                    // ni mostramos un mensaje genérico que oculte la causa real.
                    val msg = error.message?.ifBlank { "Error al registrar asistencia" }
                        ?: "Error al registrar asistencia"
                    _error.value = msg
                    onResult(false, msg)
                }
            _isLoading.value = false
        }
    }

    private fun determineAttendanceStatus(shiftId: String): AttendanceStatus {
        if (shiftId.isBlank()) return AttendanceStatus.TARDANZA
        val shift = _shifts.value.find { it.id == shiftId } ?: return AttendanceStatus.TARDANZA

        val cal = java.util.Calendar.getInstance()
        val currentMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)

        fun timeToMinutes(t: String): Int {
            val parts = t.split(":").map { it.toIntOrNull() ?: 0 }
            return (parts.getOrNull(0) ?: 0) * 60 + (parts.getOrNull(1) ?: 0)
        }

        val startMinutes = timeToMinutes(shift.startTime)
        val endMinutes = timeToMinutes(shift.endTime)

        return when {
            currentMinutes > endMinutes -> AttendanceStatus.FALLIDO
            currentMinutes < (startMinutes - 60) -> AttendanceStatus.FALLIDO
            else -> AttendanceStatus.TARDANZA
        }
    }

    fun registerManualAttendance(user: User, sede: Sede?) {
        if (sede == null) {
            _error.value = "Selecciona una sede para el registro manual"
            return
        }
        val now = Date()
        val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val checkIn = timeFormatter.format(now)
        val date = dateFormatter.format(now)
        val userName = "${user.firstName} ${user.lastName}"
        val attendance = Attendance(
            id = (nextAttendanceId++).toString(),
            userId = user.uid,
            companyId = user.companyId,
            sedeId = sede.id.ifBlank { user.sedeId },
            userName = userName,
            userImage = user.image,
            date = date,
            checkIn = checkIn,
            checkOut = "",
            status = AttendanceStatus.EXITOSO,
            type = ScanType.QR,
            location = sede.nombre,
            latitude = sede.lat,
            longitude = sede.lng
        )
        viewModelScope.launch {
            _isLoading.value = true
            attendanceRepository.saveAttendance(attendance)
                .onSuccess {
                    _lastConfirmation.value = ConfirmationData(
                        userName = userName,
                        checkIn = checkIn,
                        date = date,
                        scanType = ScanType.QR.name,
                        location = sede.nombre
                    )
                    _attendances.value = _attendances.value + attendance
                }
                .onFailure { error ->
                    _error.value = "Error al registrar asistencia: ${error.message}"
                }
            _isLoading.value = false
        }
    }

    fun getStats(): Map<AttendanceStatus, Int> {
        return _attendances.value
            .groupBy { it.status }
            .mapValues { it.value.size }
    }

    fun createEmployee(firstName: String, lastName: String, email: String, title: String, department: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val newUser = User(uid = "temp_${Date().time}", firstName = firstName, lastName = lastName, email = email)
                _lastCreatedUser.value = newUser
                _users.value = _users.value + newUser
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al registrar empleado"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun updateEmployee(uid: String, firstName: String, lastName: String, email: String, cargo: String = "", department: String = "", sedeId: String = "", shiftId: String = "") {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val success = attendanceRepository.updateEmployee(uid, firstName, lastName, email, cargo, department, sedeId, shiftId)
                if (success) {
                    _users.value = _users.value.map {
                        if (it.uid == uid) it.copy(
                            firstName = firstName,
                            lastName = lastName,
                            email = email,
                            cargo = cargo,
                            department = department,
                            sedeId = sedeId,
                            shiftId = shiftId
                        ) else it
                    }
                    _lastUpdatedUserId.value = uid
                } else {
                    _error.value = "Error al actualizar empleado en el servidor"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al actualizar empleado"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteEmployee(uid: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val deleted = attendanceRepository.deleteEmployee(uid)
                if (deleted) {
                    _users.value = _users.value.filter { it.uid != uid }
                } else {
                    _error.value = "Error al eliminar empleado"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al eliminar empleado"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private val _attendanceHistoryFlow = MutableStateFlow<List<Attendance>>(emptyList())
    val attendanceHistoryFlow: StateFlow<List<Attendance>> = _attendanceHistoryFlow.asStateFlow()

    fun observeAttendanceHistory() {
        _error.value = null

        viewModelScope.launch {
            combine(_currentCompanyId, _currentUserUid, _currentRole) { companyId, uid, role ->
                Triple(companyId, uid, role)
            }.collectLatest { (companyId, uid, role) ->
                if (companyId.isEmpty() || uid == null) return@collectLatest

                _isLoading.value = true
                try {
                    val flow = if (role == "admin")
                        attendanceRepository.observeAllAttendances(companyId)
                    else
                        attendanceRepository.observeUserAttendances(uid)

                    flow.collectLatest { history ->
                        _attendanceHistoryFlow.value = history
                        _error.value = null
                        _isLoading.value = false
                    }
                } catch (e: Exception) {
                    val errorMsg = e.message ?: ""
                    if (errorMsg.contains("index")) {
                        val missingIndex = if (role == "admin")
                            "companyId ASC, timestamp DESC"
                        else
                            "userId ASC, timestamp DESC"
                        _error.value = "Error: Falta crear el índice para el Historial ($missingIndex)"
                    }
                    // No mostrar "Error de conexión" en cada reintento: el flujo
                    // reintenta automáticamente cada 4 s. Solo se loguea.
                    android.util.Log.w("BioSecure", "Historial: ${e.message}")
                    _isLoading.value = false
                }
            }
        }
    }

    fun loadFirestoreEmployees() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                _firestoreEmployees.value = attendanceRepository.getEmployees()
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al cargar empleados"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteFirestoreEmployee(uid: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val deleted = attendanceRepository.deleteEmployee(uid)
                if (deleted) {
                    _firestoreEmployees.value = _firestoreEmployees.value.filter { it["uid"] != uid }
                } else {
                    _error.value = "Error al eliminar empleado"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al eliminar empleado"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun clearLastCreatedUser() { _lastCreatedUser.value = null }

    fun getAiAnalysis() {
        val companyId = _currentCompanyId.value
        val history = _attendanceHistoryFlow.value
        val apiKey = geminiApiKey.value
        if (companyId.isEmpty() || history.isEmpty()) return

        viewModelScope.launch {
            _aiAnalysis.value = "IA está analizando los registros..."

            val historyMaps = history.take(20).map {
                mapOf(
                    "userName" to it.userName,
                    "date" to it.date,
                    "checkIn" to it.checkIn,
                    "status" to it.status.name,
                    "location" to it.location
                )
            }

            val effectiveApiKey = geminiApiKey.value

            var success = false
            
            // Intento 1: Gemini Directo con la Key proporcionada (sin restricciones de prefijo)
            try {
                // Intentamos con el modelo más compatible
                val generativeModel = com.google.ai.client.generativeai.GenerativeModel(
                    modelName = "gemini-1.5-flash",
                    apiKey = effectiveApiKey
                )
                val prompt = "Genera un resumen ejecutivo de estos registros de asistencia (tendencias, puntualidad): " +
                    historyMaps.joinToString("\n") { "${it["userName"]}: ${it["date"]} ${it["checkIn"]} - ${it["status"]}" }
                
                val response = generativeModel.generateContent(prompt)
                val text = response.text
                if (!text.isNullOrBlank()) {
                    _aiAnalysis.value = text
                    success = true
                }
            } catch (e: Exception) {
                // Si falla, intentamos con el nombre de modelo alternativo
                try {
                    val generativeModel = com.google.ai.client.generativeai.GenerativeModel(
                        modelName = "gemini-1.5-pro",
                        apiKey = effectiveApiKey
                    )
                    val prompt = "Resumen de asistencia: " +
                        historyMaps.joinToString("\n") { "${it["userName"]}: ${it["date"]} ${it["checkIn"]} - ${it["status"]}" }
                    
                    val response = generativeModel.generateContent(prompt)
                    val text = response.text
                    if (!text.isNullOrBlank()) {
                        _aiAnalysis.value = text
                        success = true
                    }
                } catch (e2: Exception) {
                    _aiAnalysis.value = "Error con Gemini: ${e2.localizedMessage}. \n\nSugerencia: La clave proporcionada (AQ.Ab8...) no parece ser una clave estándar de Gemini AI Studio (que empiezan con AIza). Por favor, verifica tu clave en Google AI Studio."
                }
            }

            // Si el directo no funcionó, el error ya se muestra arriba
            if (!success) {
                // Opcionalmente podemos intentar el fallback de servidor aquí si existiera la función
                // functionsRepository.analyzeTrends(...)
            }
        }
    }

    fun updateUserName(name: String) {
        val uid = _currentUserUid.value ?: return
        viewModelScope.launch {
            try {
                val success = attendanceRepository.updateUserName(uid, name)
                if (!success) throw Exception("No se pudo actualizar el nombre")
                _currentUserName.value = name
                _currentUser.value = _currentUser.value?.let {
                    val parts = name.split(" ")
                    it.copy(firstName = parts.firstOrNull() ?: "", lastName = parts.drop(1).joinToString(" "))
                }
            } catch (e: Exception) {
                _error.value = "Error al actualizar nombre: ${e.message}"
            }
        }
    }

    fun clearLastUpdatedUserId() { _lastUpdatedUserId.value = null }

    fun setUserClaims(uid: String, role: String, companyId: String) {
        viewModelScope.launch {
            functionsRepository.setUserClaims(uid, role, companyId)
        }
    }

    fun toggleEmployeeStatus(uid: String, currentStatus: Boolean) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = attendanceRepository.updateEmployeeStatus(uid, !currentStatus)
            if (success) {
                _users.value = _users.value.map {
                    if (it.uid == uid) it.copy(isActive = !currentStatus) else it
                }
                _firestoreEmployees.value = _firestoreEmployees.value.map {
                    if (it["uid"] == uid) it.plus("isActive" to !currentStatus) else it
                }
            } else {
                _error.value = "Error al cambiar estado del empleado"
            }
            _isLoading.value = false
        }
    }

    fun exportAttendancesToCSV(context: android.content.Context) {
        val records = _attendanceHistoryFlow.value
        if (records.isEmpty()) return

        val fileName = "Reporte_Asistencia_${SimpleDateFormat("ddMMyyyy", Locale.getDefault()).format(Date())}.csv"
        val content = StringBuilder("Empleado,Fecha,Hora,Estado,Ubicacion\n")

        records.forEach { record ->
            content.append("${record.userName},${record.date},${record.checkIn},${record.status.name},${record.location}\n")
        }

        try {
            val file = java.io.File(context.cacheDir, fileName)
            file.writeText(content.toString())

            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.provider", file
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(intent, "Compartir Reporte BioSecure"))
        } catch (e: Exception) {
            _error.value = "Error al exportar CSV: ${e.message}"
        }
    }

    fun logout() {
        authRepository.logout()
        _currentUser.value = null
        _currentRole.value = ""
        _currentUserName.value = ""
        _currentUserUid.value = null
        _currentCompanyId.value = ""
        _lastAttendance.value = null
        _error.value = null
        _authError.value = null
        _authSuccess.value = null
        _lastConfirmation.value = null
        _attendanceHistoryFlow.value = emptyList()
    }
}

class BioSecureViewModelFactory(
    private val authRepository: AuthRepository,
    private val attendanceRepository: AttendanceRepository,
    private val functionsRepository: FunctionsRepository,
    private val themePreferences: ThemePreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BioSecureViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BioSecureViewModel(authRepository, attendanceRepository, functionsRepository, themePreferences) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
