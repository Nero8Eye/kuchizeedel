package io.github.nero8eye.kuchizeedel.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.nero8eye.kuchizeedel.KuchizeedelApp
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.ui.screens.ArticlesScreen
import io.github.nero8eye.kuchizeedel.ui.screens.CategoriesScreen
import io.github.nero8eye.kuchizeedel.ui.screens.CheckScreen
import io.github.nero8eye.kuchizeedel.ui.screens.ListDetailScreen
import io.github.nero8eye.kuchizeedel.ui.screens.ListsScreen
import io.github.nero8eye.kuchizeedel.ui.screens.MealPlanScreen
import io.github.nero8eye.kuchizeedel.ui.screens.RecipeDetailScreen
import io.github.nero8eye.kuchizeedel.ui.screens.RecipeEditScreen
import io.github.nero8eye.kuchizeedel.ui.screens.RecipesScreen
import io.github.nero8eye.kuchizeedel.ui.screens.SettingsScreen
import io.github.nero8eye.kuchizeedel.ui.screens.StockScreen

object Routes {
    const val LISTS = "lists"
    const val RECIPES = "recipes"
    const val PLAN = "plan"
    const val STOCK = "stock"
    const val ARTICLES = "articles"
    const val CATEGORIES = "categories"
    const val SETTINGS = "settings"
    const val LIST = "list/{id}"
    const val RECIPE = "recipe/{id}"
    const val RECIPE_EDIT = "recipeEdit/{id}"
    const val CHECK = "check/{mode}/{recipeId}/{servings}"

    fun list(id: Long) = "list/$id"
    fun recipe(id: Long) = "recipe/$id"
    fun recipeEdit(id: Long) = "recipeEdit/$id"
    fun checkRecipe(recipeId: Long, servings: Int) = "check/recipe/$recipeId/$servings"
    fun checkPlan() = "check/plan/0/0"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

/** Navigation actions shared by the screens. */
class Nav(private val controller: NavHostController) {
    fun back() {
        controller.popBackStack()
    }

    fun to(route: String) {
        controller.navigate(route) { launchSingleTop = true }
    }

    /** Leaves the current screen and opens [route] in its place. */
    fun replace(route: String) {
        controller.popBackStack()
        controller.navigate(route) { launchSingleTop = true }
    }
}

@Composable
fun KuchizeedelNavHost(app: KuchizeedelApp, settings: AppSettings) {
    val controller = rememberNavController()
    val nav = Nav(controller)
    val backStack by controller.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val topLevel = buildList {
        add(TopLevel(Routes.LISTS, "Listen", Icons.AutoMirrored.Filled.List))
        add(TopLevel(Routes.RECIPES, "Rezepte", Icons.Filled.Star))
        add(TopLevel(Routes.PLAN, "Wochenplan", Icons.Filled.DateRange))
        if (settings.stockEnabled) add(TopLevel(Routes.STOCK, "Vorrat", Icons.Filled.Home))
    }

    Scaffold(
        bottomBar = {
            if (topLevel.any { it.route == currentRoute }) {
                NavigationBar {
                    topLevel.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                controller.navigate(item.route) {
                                    popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = controller,
            startDestination = Routes.LISTS,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            composable(Routes.LISTS) { ListsScreen(nav, settings) }
            composable(Routes.RECIPES) { RecipesScreen(nav) }
            composable(Routes.PLAN) { MealPlanScreen(nav, settings) }
            composable(Routes.STOCK) { StockScreen(nav, settings) }
            composable(Routes.ARTICLES) { ArticlesScreen(nav, settings) }
            composable(Routes.CATEGORIES) { CategoriesScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav, settings) }
            composable(
                Routes.LIST,
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                ListDetailScreen(nav, settings, entry.arguments?.getLong("id") ?: 0L)
            }
            composable(
                Routes.RECIPE,
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                RecipeDetailScreen(nav, settings, entry.arguments?.getLong("id") ?: 0L)
            }
            composable(
                Routes.RECIPE_EDIT,
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                RecipeEditScreen(nav, entry.arguments?.getLong("id") ?: 0L)
            }
            composable(
                Routes.CHECK,
                arguments = listOf(
                    navArgument("mode") { type = NavType.StringType },
                    navArgument("recipeId") { type = NavType.LongType },
                    navArgument("servings") { type = NavType.IntType }
                )
            ) { entry ->
                CheckScreen(
                    nav = nav,
                    settings = settings,
                    mode = entry.arguments?.getString("mode") ?: "recipe",
                    recipeId = entry.arguments?.getLong("recipeId") ?: 0L,
                    servings = entry.arguments?.getInt("servings") ?: 1
                )
            }
        }
    }
}
