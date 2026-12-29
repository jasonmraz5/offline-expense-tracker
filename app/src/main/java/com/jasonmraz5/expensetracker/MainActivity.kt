package com.jasonmraz5.expensetracker

import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import com.jasonmraz5.expensetracker.data.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import org.json.JSONArray
import org.json.JSONObject

private val Green = Color(0xFF187A55)
private val Mint = Color(0xFFE5F4EC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        val dao = FinanceDatabase.get(this).financeDao()
        setContent { PeraWise(dao) }
    }
}

@Composable fun PeraWise(dao: FinanceDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transactions by dao.observeTransactions().collectAsState(initial = emptyList())
    val categories by dao.observeCategories().collectAsState(initial = emptyList())
    var tab by remember { mutableStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var pendingRestore by remember { mutableStateOf<FinanceBackup?>(null) }
    val preferences = remember { context.getSharedPreferences("perawise_settings", android.content.Context.MODE_PRIVATE) }
    var dark by remember { mutableStateOf(preferences.getBoolean("dark_theme", false)) }
    val monthKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val budgets by dao.observeBudgets(monthKey).collectAsState(initial = emptyList())
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                val json = createBackupJson(transactions, dao.getAllBudgets(), categories)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) } ?: error("Could not write backup file")
            }.onSuccess { Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show() }
             .onFailure { Toast.makeText(context, "Backup failed: ${it.localizedMessage ?: "unknown error"}", Toast.LENGTH_LONG).show() }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Could not read backup file")
                parseBackupJson(json)
            }.onSuccess { pendingRestore = it }
             .onFailure { Toast.makeText(context, "Restore failed: ${it.localizedMessage ?: "invalid backup"}", Toast.LENGTH_LONG).show() }
        }
    }
    val monthItems = transactions.filter { SimpleDateFormat("yyyy-MM", Locale.US).format(Date(it.date)) == monthKey }
    val income = monthItems.filter { it.type == "Income" }.sumOf { it.amount }
    val expense = monthItems.filter { it.type == "Expense" }.sumOf { it.amount }
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF72D6A5), onPrimary = Color(0xFF063B27), primaryContainer = Color(0xFF214C38), onPrimaryContainer = Color(0xFFD5F5E2), secondary = Color(0xFFB7D9C7), background = Color(0xFF101713), onBackground = Color(0xFFE7EEE9), surface = Color(0xFF19231D), onSurface = Color(0xFFE7EEE9), surfaceVariant = Color(0xFF29362F), onSurfaceVariant = Color(0xFFB8C7BE), error = Color(0xFFFF8A80), errorContainer = Color(0xFF5B2925), onErrorContainer = Color(0xFFFFDAD5)) else lightColorScheme(primary = Green, onPrimary = Color.White, primaryContainer = Mint, onPrimaryContainer = Color(0xFF123B2B), background = Color(0xFFF5F7F5), surface = Color.White, surfaceVariant = Color(0xFFE9EFEB), onSurfaceVariant = Color(0xFF58665E), error = Color(0xFFB3261E), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002))) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("EXPENSE TRACKER", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp); Text(listOf("Your money, in focus","Transactions","Monthly budgets","Your insights")[tab], fontSize = 23.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground) }; IconButton(onClick = { dark = !dark; preferences.edit().putBoolean("dark_theme", dark).apply() }) { Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle theme") } } },
            bottomBar = { NavigationBar { listOf(Icons.Default.Home, Icons.Default.ReceiptLong, Icons.Default.Savings, Icons.Default.BarChart).forEachIndexed { i, icon -> NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, null) }, label = { Text(listOf("Home","Activity","Budgets","Reports")[i]) }) } } },
            floatingActionButton = { if (tab < 2) FloatingActionButton(onClick = { editing = null; showAdd = true }, containerColor = Green, contentColor = Color.White) { Icon(Icons.Default.Add, "Add transaction") } }
        ) { pad -> Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 18.dp)) {
            when(tab) {
                0 -> Dashboard(income, expense, monthItems.sortedByDescending { it.date }.take(5), onAll = { tab = 1 }, onEdit = { editing = it; showAdd = true })
                1 -> ActivityScreen(transactions, onEdit = { editing = it; showAdd = true }, onDelete = { scope.launch { dao.deleteTransaction(it) } }, onBackup = { backupLauncher.launch("perawise-backup.json") }, onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/json", "application/octet-stream")) })
                2 -> BudgetScreen(budgets, monthItems, categories.filter { it.type=="Expense" }.map { it.name }.distinct(), onSave = { c,a -> scope.launch { dao.saveBudget(BudgetEntity(c,monthKey,a)) } }, onDeleteBudget = { b -> scope.launch { dao.deleteBudget(b) } }, onAddCategory = { c -> scope.launch { dao.addCategory(CategoryEntity(c,"Expense")) } })
                3 -> ReportsScreen(income, expense, monthItems)
            }
        } }
        if (showAdd) TransactionDialog(editing, categories.map { it.name }, onDismiss = { showAdd = false }, onSave = { item -> scope.launch { if (item.id == 0L) dao.insertTransaction(item) else dao.updateTransaction(item) }; showAdd = false }, onCategory = { name,type -> scope.launch { dao.addCategory(CategoryEntity(name,type)) } })
        pendingRestore?.let { backup ->
            AlertDialog(
                onDismissRequest = { pendingRestore = null },
                title = { Text("Restore this backup?") },
                text = { Text("This replaces all current transactions, budgets, and custom categories on this device with the backup data.") },
                confirmButton = { TextButton(onClick = {
                    scope.launch {
                        runCatching { dao.restoreBackup(backup.transactions, backup.budgets, backup.categories) }
                            .onSuccess { Toast.makeText(context, "Backup restored", Toast.LENGTH_LONG).show() }
                            .onFailure { Toast.makeText(context, "Restore failed: ${it.localizedMessage ?: "unknown error"}", Toast.LENGTH_LONG).show() }
                    }
                    pendingRestore = null
                }) { Text("Restore", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable private fun Dashboard(income: Double, expense: Double, recent: List<TransactionEntity>, onAll:()->Unit, onEdit:(TransactionEntity)->Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(shape = RoundedCornerShape(26.dp), color = Color(0xFF173F30), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(22.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text("THIS MONTH", color = Color(0xFFB7D9C7), fontSize = 11.sp, letterSpacing = 1.5.sp); Spacer(Modifier.weight(1f)); Icon(Icons.Default.TrendingUp, null, tint = Color(0xFFB7D9C7)) }; Text("₱${money(income-expense)}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top=8.dp)); Text("Net cash flow", color = Color(0xFFB7D9C7), fontSize = 13.sp); Row(Modifier.fillMaxWidth().padding(top=22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Metric("Income",income,true,Modifier.weight(1f)); Metric("Expenses",expense,false,Modifier.weight(1f)) } } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Recent activity", fontSize = 18.sp, fontWeight = FontWeight.Bold); TextButton(onClick=onAll) { Text("See all") } }
        if (recent.isEmpty()) EmptyState("Nothing here yet","Add your first transaction to see your money at a glance.") else recent.forEach { TransactionRow(it, onClick = { onEdit(it) }) }
        Text("Your finances stay on this device.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(vertical=12.dp))
    }
}
@Composable private fun Metric(label:String, amount:Double, positive:Boolean, modifier:Modifier=Modifier) { Column(modifier) { Text(label, color=Color(0xFFB7D9C7), fontSize=12.sp); Text("₱${money(amount)}", color=Color.White, fontSize=18.sp, fontWeight=FontWeight.SemiBold) } }

@Composable private fun ActivityScreen(items:List<TransactionEntity>, onEdit:(TransactionEntity)->Unit, onDelete:(TransactionEntity)->Unit, onBackup:()->Unit, onRestore:()->Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var pendingDelete by remember { mutableStateOf<TransactionEntity?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write("Date,Type,Title,Category,Amount,Note\n")
                    items.forEach { row ->
                        val values = listOf(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(row.date)), row.type, row.title, row.category, row.amount.toString(), row.note)
                        writer.write(values.joinToString(",") { csvCell(it) })
                        writer.write("\n")
                    }
                } ?: error("Could not open the selected file")
            }.onSuccess { Toast.makeText(context, "CSV exported", Toast.LENGTH_SHORT).show() }
             .onFailure { Toast.makeText(context, "Export failed: ${it.localizedMessage ?: "unknown error"}", Toast.LENGTH_LONG).show() }
        }
    }
    val shown = items.filter { (query.isBlank() || it.title.contains(query,true) || it.category.contains(query,true) || it.note.contains(query,true)) && (filter=="All" || it.type==filter) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            OutlinedTextField(query,{query=it},modifier=Modifier.weight(1f),placeholder={Text("Search transactions")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true)
            IconButton(onClick={ launcher.launch("perawise-transactions.csv") }) { Icon(Icons.Default.FileDownload,"Export CSV") }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(vertical=8.dp)) {
            listOf("All","Income","Expense").forEach { FilterChip(selected=filter==it,onClick={filter=it},label={Text(it)}) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick=onBackup, modifier=Modifier.weight(1f)) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(6.dp)); Text("Backup") }
            OutlinedButton(onClick=onRestore, modifier=Modifier.weight(1f)) { Icon(Icons.Default.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore") }
        }
        if(shown.isEmpty()) EmptyState("No matching transactions","Try another search or add a transaction.")
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(4.dp)) { items(shown,key={it.id}) { item -> TransactionRow(item,{onEdit(item)},onDelete={pendingDelete=item}) } }
    }
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest={ pendingDelete=null },
            title={ Text("Delete transaction?") },
            text={ Text("${item.title} will be permanently removed from this device.") },
            confirmButton={ TextButton(onClick={ onDelete(item); pendingDelete=null }) { Text("Delete", color=MaterialTheme.colorScheme.error) } },
            dismissButton={ TextButton(onClick={pendingDelete=null}) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BudgetScreen(budgets:List<BudgetEntity>, items:List<TransactionEntity>, categories:List<String>, onSave:(String,Double)->Unit, onDeleteBudget:(BudgetEntity)->Unit, onAddCategory:(String)->Unit) {
    var category by remember { mutableStateOf("Food") }; var amount by remember { mutableStateOf("") }; var newCategory by remember { mutableStateOf("") }; var budgetError by remember { mutableStateOf<String?>(null) }; var pendingDelete by remember { mutableStateOf<BudgetEntity?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val options = (listOf("Food","Transport","Bills","Shopping","Health","Entertainment","Other") + categories).distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("Set a monthly limit for the categories that matter most.", color=muted, fontSize=13.sp)
        Card(shape=RoundedCornerShape(20.dp)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) { Text("Create a budget",fontWeight=FontWeight.Bold); var expanded by remember { mutableStateOf(false) }; ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=!expanded}) { OutlinedTextField(category,{category=it},Modifier.menuAnchor().fillMaxWidth(),readOnly=true,label={Text("Category")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)}); ExposedDropdownMenu(expanded,{expanded=false}) { options.forEach { DropdownMenuItem(text={Text(it)},onClick={category=it;expanded=false}) } } }; OutlinedTextField(amount,{amount=it;budgetError=null},label={Text("Monthly limit (₱)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth()); budgetError?.let { Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp) }; Button(onClick={val value=amount.trim().replace(",","").toDoubleOrNull(); if(value==null || !value.isFinite() || value<=0) budgetError="Enter a valid monthly limit greater than ₱0." else { onSave(category,value);amount="";budgetError=null }},modifier=Modifier.fillMaxWidth()) { Text("Save budget") } } }
        budgets.forEach { b -> val spent=items.filter{it.type=="Expense" && it.category==b.category}.sumOf{it.amount}; val ratio=(spent/b.amount).toFloat(); val over=spent>b.amount; Card(shape=RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { Row(verticalAlignment=Alignment.CenterVertically) { Text(b.category,fontWeight=FontWeight.SemiBold); Spacer(Modifier.weight(1f)); Text("${(ratio*100).toInt()}%",color=if(over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold); IconButton(onClick={category=b.category;amount=b.amount.toString()}) { Icon(Icons.Default.Edit,"Edit ${b.category} budget",tint=MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick={pendingDelete=b}) { Icon(Icons.Default.DeleteOutline,"Delete ${b.category} budget",tint=MaterialTheme.colorScheme.onSurfaceVariant) } }; LinearProgressIndicator(progress={ratio.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(8.dp),color=if(over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,trackColor=MaterialTheme.colorScheme.surfaceVariant); Text(if(over) "Over budget by ₱${money(spent-b.amount)} · ₱${money(spent)} of ₱${money(b.amount)}" else "₱${money(spent)} of ₱${money(b.amount)}",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=12.sp) } } }
        Card(shape=RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { Text("Add a custom category",fontWeight=FontWeight.Bold); OutlinedTextField(newCategory,{newCategory=it},modifier=Modifier.fillMaxWidth(),label={Text("Category name")},singleLine=true); OutlinedButton(onClick={if(newCategory.isNotBlank()){onAddCategory(newCategory.trim());newCategory=""}},modifier=Modifier.fillMaxWidth()) { Text("Add category") } } }
    }
    pendingDelete?.let { budget -> AlertDialog(onDismissRequest={pendingDelete=null},title={Text("Delete ${budget.category} budget?")},text={Text("This removes the monthly limit. Your transactions will not be affected.")},confirmButton={TextButton(onClick={onDeleteBudget(budget);pendingDelete=null}){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={pendingDelete=null}){Text("Cancel")}}) }
}

private val ChartPalette = listOf(Color(0xFF187A55), Color(0xFF4D9B82), Color(0xFF83BFA4), Color(0xFFE0A458), Color(0xFFCB756A), Color(0xFF7187B8), Color(0xFF9B82B8))

@Composable private fun ReportsScreen(income:Double,expense:Double,items:List<TransactionEntity>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val groups=items.filter{it.type=="Expense"}.groupBy{it.category}.mapValues{e->e.value.sumOf{it.amount}}.toList().sortedByDescending{it.second}
    val total=groups.sumOf{it.second}
    val max=groups.maxOfOrNull{it.second}?.coerceAtLeast(1.0)?:1.0
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Card(shape=RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Monthly overview",fontWeight=FontWeight.Bold,fontSize=18.sp)
                ReportLine("Income",income,MaterialTheme.colorScheme.primary)
                ReportLine("Expenses",expense,MaterialTheme.colorScheme.error)
                HorizontalDivider()
                ReportLine("Net",income-expense,MaterialTheme.colorScheme.onSurface)
            }
        }
        Text("Spending by category",fontWeight=FontWeight.Bold,fontSize=18.sp)
        if(groups.isEmpty()) EmptyState("No spending to report","Your expense breakdown will appear here.")
        else {
            Card(shape=RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(184.dp),contentAlignment=Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                            var angle=-90f
                            groups.forEachIndexed { index, entry ->
                                val sweep=(entry.second/total*360.0).toFloat()
                                drawArc(color=ChartPalette[index%ChartPalette.size],startAngle=angle,sweepAngle=(sweep-2f).coerceAtLeast(0.5f),useCenter=false,style=Stroke(width=22.dp.toPx(),cap=StrokeCap.Round))
                                angle+=sweep
                            }
                        }
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("TOTAL SPENT",fontSize=10.sp,color=muted,letterSpacing=1.sp)
                            Text("₱${money(total)}",fontSize=20.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                    groups.forEachIndexed { index, entry ->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Surface(shape=CircleShape,color=ChartPalette[index%ChartPalette.size],modifier=Modifier.size(10.dp)) {}
                            Text(entry.first,modifier=Modifier.weight(1f).padding(start=10.dp),fontWeight=FontWeight.Medium)
                            Text("${(entry.second/total*100).toInt()}%",color=muted,fontSize=12.sp,modifier=Modifier.padding(end=12.dp))
                            Text("₱${money(entry.second)}",fontWeight=FontWeight.SemiBold)
                        }
                    }
                }
            }
            Text("Spending distribution for this month.",color=muted,fontSize=12.sp)
        }
        Text("Reports reflect the current month.",color=muted,fontSize=12.sp)
    }
}
@Composable private fun ReportLine(label:String,value:Double,color:Color) { Row(verticalAlignment=Alignment.CenterVertically) { Text(label,color=MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.weight(1f)); Text("₱${money(value)}",fontWeight=FontWeight.Bold,color=color) } }

@Composable private fun TransactionRow(item:TransactionEntity,onClick:()->Unit,onDelete:(()->Unit)?=null) { Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically) { Surface(shape=CircleShape,color=if(item.type=="Income") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,modifier=Modifier.size(42.dp)) { Box(contentAlignment=Alignment.Center) { Icon(if(item.type=="Income") Icons.Default.SouthWest else Icons.Default.NorthEast,null,tint=if(item.type=="Income") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) } }; Column(Modifier.weight(1f).padding(start=12.dp)) { Text(item.title,fontWeight=FontWeight.SemiBold); Text("${item.category} · ${SimpleDateFormat("MMM d",Locale.getDefault()).format(Date(item.date))}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }; Text("${if(item.type=="Income") "+" else "−"}₱${money(item.amount)}",fontWeight=FontWeight.Bold,color=if(item.type=="Income") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface); if(onDelete!=null) IconButton(onClick=onDelete) { Icon(Icons.Default.DeleteOutline,"Delete",tint=MaterialTheme.colorScheme.onSurfaceVariant) } } }
@Composable private fun EmptyState(title:String,subtitle:String) { Column(Modifier.fillMaxWidth().padding(vertical=36.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) { Icon(Icons.Default.Inbox,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(36.dp)); Text(title,fontWeight=FontWeight.SemiBold); Text(subtitle,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp) } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TransactionDialog(existing:TransactionEntity?,categories:List<String>,onDismiss:()->Unit,onSave:(TransactionEntity)->Unit,onCategory:(String,String)->Unit) {
    var title by remember { mutableStateOf(existing?.title?:"") }; var amount by remember { mutableStateOf(existing?.amount?.toString()?:"") }; var type by remember { mutableStateOf(existing?.type?:"Expense") }; var category by remember { mutableStateOf(existing?.category?:"Food") }; var note by remember { mutableStateOf(existing?.note?:"") }; var expanded by remember { mutableStateOf(false) }; var validationMessage by remember { mutableStateOf<String?>(null) }
    val options=(if(type=="Expense") listOf("Food","Transport","Bills","Shopping","Health","Entertainment","Other") else listOf("Salary","Business","Gift","Other"))+categories
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(existing==null)"New transaction" else "Edit transaction",fontWeight=FontWeight.Bold)},text={ Column(verticalArrangement=Arrangement.spacedBy(10.dp)) { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { FilterChip(selected=type=="Expense",onClick={type="Expense";category="Food"},label={Text("Expense")}); FilterChip(selected=type=="Income",onClick={type="Income";category="Salary"},label={Text("Income")}) }; OutlinedTextField(title,{title=it},label={Text("Title")},singleLine=true,modifier=Modifier.fillMaxWidth()); OutlinedTextField(amount,{amount=it;validationMessage=null},label={Text("Amount (₱)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth()); validationMessage?.let { Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp) }; ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=!expanded}) { OutlinedTextField(category,{category=it},Modifier.menuAnchor().fillMaxWidth(),readOnly=true,label={Text("Category")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)}); ExposedDropdownMenu(expanded,{expanded=false}) { options.distinct().forEach{DropdownMenuItem(text={Text(it)},onClick={category=it;expanded=false})} } }; OutlinedTextField(note,{note=it},label={Text("Note (optional)")},modifier=Modifier.fillMaxWidth()) } },confirmButton={TextButton(onClick={val value=amount.trim().replace(",","").toDoubleOrNull(); validationMessage=when { title.isBlank() -> "Enter a title."; value==null || !value.isFinite() || value<=0 -> "Enter an amount greater than ₱0."; else -> null }; if(validationMessage==null && value!=null) onSave(TransactionEntity(id=existing?.id?:0,title=title.trim(),amount=value,type=type,category=category,note=note,date=existing?.date?:System.currentTimeMillis()))}) { Text("Save") }},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
private data class FinanceBackup(val transactions: List<TransactionEntity>, val budgets: List<BudgetEntity>, val categories: List<CategoryEntity>)

private fun createBackupJson(transactions: List<TransactionEntity>, budgets: List<BudgetEntity>, categories: List<CategoryEntity>): String {
    val root = JSONObject().put("format", "perawise-backup").put("version", 1)
    root.put("transactions", JSONArray().apply { transactions.forEach { item ->
        put(JSONObject().put("id", item.id).put("title", item.title).put("amount", item.amount).put("type", item.type).put("category", item.category).put("note", item.note).put("date", item.date))
    } })
    root.put("budgets", JSONArray().apply { budgets.forEach { item ->
        put(JSONObject().put("category", item.category).put("monthKey", item.monthKey).put("amount", item.amount))
    } })
    root.put("categories", JSONArray().apply { categories.forEach { item ->
        put(JSONObject().put("name", item.name).put("type", item.type))
    } })
    return root.toString(2)
}

private fun parseBackupJson(source: String): FinanceBackup {
    val root = JSONObject(source)
    require(root.optString("format") == "perawise-backup" && root.optInt("version") == 1) { "Unsupported backup file" }
    val transactionsJson = root.getJSONArray("transactions")
    val budgetsJson = root.getJSONArray("budgets")
    val categoriesJson = root.getJSONArray("categories")
    val transactions = (0 until transactionsJson.length()).map { index ->
        val item = transactionsJson.getJSONObject(index)
        val amount = item.getDouble("amount")
        val type = item.getString("type")
        require(amount.isFinite() && amount > 0 && (type == "Income" || type == "Expense")) { "Invalid transaction in backup" }
        TransactionEntity(item.getLong("id"), item.getString("title"), amount, type, item.getString("category"), item.optString("note"), item.getLong("date"))
    }
    val budgets = (0 until budgetsJson.length()).map { index ->
        val item = budgetsJson.getJSONObject(index)
        val amount = item.getDouble("amount")
        require(amount.isFinite() && amount > 0 && item.getString("monthKey").matches(Regex("\\d{4}-\\d{2}"))) { "Invalid budget in backup" }
        BudgetEntity(item.getString("category"), item.getString("monthKey"), amount)
    }
    val categories = (0 until categoriesJson.length()).map { index ->
        val item = categoriesJson.getJSONObject(index)
        val type = item.getString("type")
        require(type == "Income" || type == "Expense") { "Invalid category in backup" }
        CategoryEntity(item.getString("name"), type)
    }
    return FinanceBackup(transactions, budgets, categories)
}

private fun csvCell(value:String) = "\"" + value.replace("\"","\"\"") + "\""
private fun money(value:Double)=String.format(Locale.US,"%,.2f",value)
