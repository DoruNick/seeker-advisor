package com.seeker_advisor

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal enum class Topic(val title:String,val roTitle:String,val body:String,val roBody:String) {
    RADAR("Crypto Radar","Crypto Radar",
        "Search by name, symbol, mint or QR. Check the mint before selecting a match. Volume covers 24 hours. Total reserves estimate liquidity across reported pools.",
        "Caută după nume, simbol, mint sau QR. Verifică mintul înainte de selecție. Volumul acoperă 24 de ore. Rezervele totale estimează lichiditatea pool-urilor raportate."),
    ALERT("Smart Alerts","Alerte inteligente",
        "Save Alert stores one threshold per direction and metric. Active enables checks, Inactive keeps the rule. Check Alerts Now requests the latest available quote, which may be cached. A crossing alerts once. A valid reading outside the condition re-arms it. Missing data does not re-arm it.",
        "Salvează alerta păstrează un prag pe sens și indicator. Inactivă păstrează regula fără verificări. Verifică acum cere ultima cotație disponibilă, posibil din cache. Primești o alertă la atingerea pragului. Se rearmează după o valoare validă în afara condiției. Datele lipsă nu o rearmează."),
    BACKGROUND("Monitoring","Monitorizare",
        "Radar checks the selected asset while open. Enable notifications and background monitoring in Settings for periodic checks, typically 15 minutes or longer. Fast mode waits one interval on start and for each newly saved rule. Check Alerts Now remains manual. Its ongoing notification indicates a service, not a threshold crossing. Stop fast mode leaves periodic checks and rules intact. Sleep, network and quotas may delay checks. Reopen after force stop. Restart fast mode after reboot.",
        "Radar verifică activul selectat cât este deschis. În Setări activează notificările și monitorizarea periodică la 15 minute sau mai mult. Modul rapid așteaptă un interval la pornire și pentru fiecare regulă nou salvată. Verificarea manuală rămâne disponibilă. Notificarea permanentă indică serviciul, nu atingerea pragului. Oprirea modului rapid păstrează regulile și verificările periodice. Repausul, rețeaua și cotele pot întârzia verificările. Redeschide după oprire forțată. Repornește modul rapid după repornirea telefonului."),
    GUARD("Token Guard","Token Guard",
        "Scan a plain mint. Expand each indicator to see what it means. Unknown means evidence is missing. Authorities and concentrated holdings deserve review. A favorable signal does not rule out other risks.",
        "Scanează o adresă mint simplă. Atinge fiecare indicator pentru detalii. Necunoscut înseamnă că lipsesc dovezi. Verifică autoritățile și concentrarea deținerilor. Un semnal favorabil nu exclude alte riscuri."),
    SCORE("GeckoTerminal Score","Scor GeckoTerminal",
        "A provider score from 0 to 100. A high score cannot guarantee safety or prevent losses.",
        "Scor între 0 și 100 furnizat de GeckoTerminal. Un scor mare nu garantează siguranța și nu exclude pierderile."),
    HOLDERS("Top 10 holders","Primele 10 adrese",
        "The sum of up to ten reported addresses includes the largest address. Pools and protocols may hold funds for many people.",
        "Totalul pentru cel mult zece adrese include adresa principală. Pool-urile și protocoalele pot reprezenta mai multe persoane."),
    LIQUIDITY("Liquidity, volume and age","Lichiditate, volum și vechime",
        "Volume measures trading over 24 hours. Pool liquidity measures reserves in one pair. Thin liquidity can amplify price moves. Token age starts at creation. Pool age starts when the pair is created.",
        "Volumul măsoară tranzacțiile din 24 de ore. Lichiditatea unui pool reprezintă rezervele unei perechi. Lichiditatea mică poate amplifica variațiile de preț. Tokenul și perechea pot avea date de creare diferite."),
    RECOVERY("Recovery","Recovery",
        "Enter units held and either total cost or average paid per unit. Average cost is the break-even price before fees. Capital recovery compares current value with known cost. Required growth measures the increase needed to break even. Unknown costs produce no return estimate.",
        "Introdu cantitatea și costul total sau media plătită pe unitate. Media este pragul de rentabilitate înainte de taxe. Capitalul recuperat compară valoarea curentă cu costul cunoscut. Creșterea necesară arată cât lipsește până la rentabilitate. Fără cost nu se estimează randamentul."),
    SIM("Price and average cost","Preț și cost mediu",
        "A target is a hypothetical future price. Additional investment tests how a new amount and purchase price affect your average. Examples are calculations, not forecasts or advice. Only Save Investment updates saved entries.",
        "Ținta este un preț viitor ipotetic. O investiție suplimentară arată cum o sumă nouă și prețul de achiziție afectează media. Exemplele sunt calcule, nu prognoze sau recomandări. Doar salvarea investiției actualizează pozițiile."),
    PULSE("Market Pulse","Market Pulse",
        "Market cap is the market value of circulating supply. Dominance is its share of total market value. Movers rank percentage changes. Trending measures attention. Expand a row to check its Solana mint.",
        "Capitalizarea este valoarea de piață a unităților în circulație. Dominanța este ponderea în piața totală. Clasamentele de randament ordonează variații procentuale. Popularitatea măsoară interesul. Extinde rândul pentru verificarea mintului."),
    CHART("Reading charts","Citirea graficelor",
        "Tap or drag to inspect a real observation in local time. Green and red compare the last and first available values. Missing periods may shorten coverage. Historical ranges are not predictions.",
        "Atinge sau glisează pe grafic pentru o observație reală în ora locală. Verde și roșu compară ultima și prima valoare disponibile. Unele perioade pot fi incomplete. Istoricul nu este o predicție."),
    WALLET("Wallet and networks","Portofel și rețele",
        "Devnet is used for signing a test message. Mainnet reads real public balances without a transaction. Native SOL has no SPL mint. Token Guard uses Wrapped SOL (WSOL) for on-chain checks only. Their balances are separate.",
        "Devnet servește la semnarea unui mesaj de test. Mainnet citește soldurile publice reale fără tranzacții. SOL nativ nu are mint SPL. Token Guard folosește Wrapped SOL (WSOL) pentru verificările on-chain. Soldurile sunt separate.")
}

@Composable internal fun Help(topic:Topic) {
    var open by rememberSaveable(topic.name) { mutableStateOf(false) }
    TextButton(onClick={open=!open},contentPadding=PaddingValues(horizontal=4.dp)) {
        Text("ⓘ  "+tr(topic.title,topic.roTitle))
    }
    if(open) Text(tr(topic.body,topic.roBody),style=MaterialTheme.typography.bodyMedium)
}

@Composable internal fun Guide() {
    var open by rememberSaveable { mutableStateOf(false) }
    Block {
        OutlinedButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) {
            Text("ⓘ  "+tr("User Guide","Ghid de utilizare")+if(open)" −" else " +")
        }
        if(open) Topic.entries.forEach { Help(it) }
    }
}
