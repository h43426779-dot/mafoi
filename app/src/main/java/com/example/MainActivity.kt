package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.signOutUser
import com.example.data.FormRepository
import com.example.ui.FormDetailViewModel
import com.example.ui.FormsHomeViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FormDetailScreen
import com.example.ui.screens.FormsHomeScreen
import com.example.ui.theme.FormForgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private const val ROUTE_HOME = "home"
private const val ROUTE_FORM_DETAIL = "form/{formId}"

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FormForgeTheme {
                FormForgeApp()
            }
        }
    }
}

@Composable
fun FormForgeApp(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedNavHost(user = user)
        }
    }
}

@Composable
private fun AuthenticatedNavHost(user: FirebaseUser) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val homeViewModel: FormsHomeViewModel = viewModel(
        key = "home_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                FormsHomeViewModel(
                    repository = FormRepository(db),
                    currentUserId = user.uid,
                )
            }
        }
    )

    val isAdmin by homeViewModel.isAdmin.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
    ) {
        composable(ROUTE_HOME) {
            FormsHomeScreen(
                viewModel = homeViewModel,
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "User",
                userEmail = user.email.orEmpty(),
                onOpenForm = { formId ->
                    navController.navigate("form/$formId")
                },
                onSignOut = {
                    signOutUser(credentialManager, scope)
                }
            )
        }

        composable(
            route = ROUTE_FORM_DETAIL,
            arguments = listOf(navArgument("formId") { type = NavType.StringType })
        ) { backStackEntry ->
            val formId = backStackEntry.arguments?.getString("formId").orEmpty()
            val detailViewModel: FormDetailViewModel = viewModel(
                key = "detail_${user.uid}_$formId",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        FormDetailViewModel(
                            repository = FormRepository(db),
                            formId = formId,
                            currentUserId = user.uid,
                            initialAdminFlag = isAdmin,
                        )
                    }
                }
            )

            FormDetailScreen(
                viewModel = detailViewModel,
                currentUserId = user.uid,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
