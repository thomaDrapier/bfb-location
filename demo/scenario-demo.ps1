<#
.SYNOPSIS
    Scénario de démonstration du BFB de location automobile : il rejoue, une par une,
    les règles métier du sujet en appelant l'API REST.

.DESCRIPTION
    Prérequis : l'application doit venir d'être démarrée avec le profil « demo »
    (jeu de données d'exemple + horloge réglable) :

        .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"

    Puis, dans un autre terminal :

        .\demo\scenario-demo.ps1              # avec une pause entre chaque étape
        .\demo\scenario-demo.ps1 -SansPause   # d'une traite

.PARAMETER Base
    Adresse de l'application (http://localhost:8080 par défaut).

.PARAMETER SansPause
    Enchaîne toutes les étapes sans attendre la touche Entrée.
#>
param(
    [string]$Base = "http://localhost:8080",
    [switch]$SansPause
)

$ErrorActionPreference = "Stop"
$utf8 = [System.Text.Encoding]::UTF8
try { [Console]::OutputEncoding = $utf8 } catch { }

# ---------------------------------------------------------------------------
# Outils
# ---------------------------------------------------------------------------

# Appelle l'API et renvoie le code HTTP et le JSON décodé, que l'appel réussisse ou non.
function Appeler {
    param([string]$Methode, [string]$Chemin, $Corps = $null)

    $parametres = @{ Method = $Methode; Uri = "$Base$Chemin"; UseBasicParsing = $true }
    if ($null -ne $Corps) {
        $parametres.Body = $utf8.GetBytes(($Corps | ConvertTo-Json -Depth 5))
        $parametres.ContentType = "application/json; charset=utf-8"
    }

    try {
        $reponse = Invoke-WebRequest @parametres
        $statut = [int]$reponse.StatusCode
        $texte = $utf8.GetString($reponse.RawContentStream.ToArray())
    }
    catch {
        # Une réponse 4xx est une erreur pour PowerShell : on récupère quand même son contenu.
        $refus = $_.Exception.Response
        if ($null -eq $refus) { throw }
        $statut = [int]$refus.StatusCode
        if ($refus -is [System.Net.HttpWebResponse]) {
            $flux = $refus.GetResponseStream()
            if ($flux.CanSeek) { $flux.Position = 0 }
            $texte = (New-Object System.IO.StreamReader($flux, $utf8)).ReadToEnd()
        }
        else {
            $texte = $_.ErrorDetails.Message
        }
    }

    $donnees = $null
    if ($texte) { $donnees = $texte | ConvertFrom-Json }
    return [pscustomobject]@{ Statut = $statut; Donnees = $donnees }
}

function Etape {
    param([string]$Titre, [string]$Regle = "")
    Write-Host ""
    Write-Host ("=" * 78) -ForegroundColor DarkCyan
    Write-Host " $Titre" -ForegroundColor Cyan
    if ($Regle) { Write-Host " Sujet : « $Regle »" -ForegroundColor DarkGray }
    Write-Host ("=" * 78) -ForegroundColor DarkCyan
}

# Affiche le résultat d'un appel et vérifie que le code HTTP est bien celui attendu.
function Montrer {
    param([string]$Action, $Reponse, [int]$Attendu)
    $couleur = "Green"
    if ($Reponse.Statut -ge 400) { $couleur = "Yellow" }
    Write-Host ""
    Write-Host " > $Action" -ForegroundColor White
    Write-Host "   HTTP $($Reponse.Statut)" -ForegroundColor $couleur -NoNewline
    if ($Reponse.Statut -ge 400 -and $null -ne $Reponse.Donnees) {
        Write-Host "  [$($Reponse.Donnees.code)]" -ForegroundColor $couleur
        Write-Host "   $($Reponse.Donnees.detail)" -ForegroundColor Gray
    }
    else {
        Write-Host ""
    }
    if ($Reponse.Statut -ne $Attendu) {
        Write-Host "   !! Code HTTP inattendu : $Attendu était attendu." -ForegroundColor Red
        $script:anomalies++
    }
}

function Jour {
    param([int]$Decalage)
    return $script:aujourdhui.AddDays($Decalage).ToString("yyyy-MM-dd")
}

# Selon la version de PowerShell, une date JSON arrive sous forme de texte ou de date.
function EnTexte {
    param($Date)
    if ($Date -is [datetime]) { return $Date.ToString("yyyy-MM-dd") }
    return [string]$Date
}

function AfficherContrats {
    $contrats = (Appeler GET "/api/v1/contrats").Donnees
    $lignes = foreach ($contrat in $contrats) {
        [pscustomobject]@{
            Client   = $script:nomsClients[$contrat.clientId]
            Vehicule = $script:nomsVehicules[$contrat.vehiculeId]
            Debut    = EnTexte $contrat.dateDebut
            Fin      = EnTexte $contrat.dateFin
            Etat     = $contrat.etat
            Motif    = $contrat.motifCloture
        }
    }
    ($lignes | Format-Table -AutoSize | Out-String).TrimEnd() | Write-Host
}

function AfficherVehicules {
    $vehicules = (Appeler GET "/api/v1/vehicules").Donnees
    ($vehicules | Select-Object immatriculation, marque, modele, motorisation, etat |
        Format-Table -AutoSize | Out-String).TrimEnd() | Write-Host
}

function Attendre {
    if (-not $SansPause) {
        Write-Host ""
        [void](Read-Host " [Entrée] pour continuer")
    }
}

# ---------------------------------------------------------------------------
# Vérifications avant de commencer
# ---------------------------------------------------------------------------

$anomalies = 0

try {
    $horloge = Appeler GET "/api/v1/demo/horloge"
}
catch {
    Write-Host "L'application ne répond pas sur $Base. Démarrez-la avec le profil « demo »." -ForegroundColor Red
    exit 1
}
if ($horloge.Statut -ne 200) {
    Write-Host "L'horloge de démonstration est absente : relancez l'application avec le profil « demo »." -ForegroundColor Red
    exit 1
}

$clients = (Appeler GET "/api/v1/clients").Donnees
$vehicules = (Appeler GET "/api/v1/vehicules").Donnees
$contratsInitiaux = (Appeler GET "/api/v1/contrats").Donnees
if ($horloge.Donnees.imposee -or @($clients).Count -ne 3 -or @($vehicules).Count -ne 4 -or @($contratsInitiaux).Count -ne 4) {
    Write-Host "Les données ne sont plus dans leur état initial : redémarrez l'application (profil « demo ») avant de rejouer le scénario." -ForegroundColor Red
    exit 1
}

$aujourdhui = [datetime]::ParseExact((EnTexte $horloge.Donnees.date), "yyyy-MM-dd", $null)

$nomsClients = @{}
foreach ($client in $clients) { $nomsClients[$client.id] = "$($client.prenom) $($client.nom)" }
$nomsVehicules = @{}
foreach ($vehicule in $vehicules) { $nomsVehicules[$vehicule.id] = "$($vehicule.marque) $($vehicule.modele)" }

$marie = $clients | Where-Object { $_.nom -eq "Dupont" }
$karim = $clients | Where-Object { $_.nom -eq "Benali" }
$helene = $clients | Where-Object { $_.nom -eq "Martin" }
$clio = $vehicules | Where-Object { $_.immatriculation -eq "AB-123-CD" }
$tesla = $vehicules | Where-Object { $_.immatriculation -eq "IJ-789-KL" }
$yaris = $vehicules | Where-Object { $_.immatriculation -eq "MN-012-OP" }

# ---------------------------------------------------------------------------
# Le scénario
# ---------------------------------------------------------------------------

Etape "0. Situation de départ (nous sommes le $(Jour 0))"
Write-Host ""
Write-Host " Le parc :" -ForegroundColor White
AfficherVehicules
Write-Host ""
Write-Host " Les contrats :" -ForegroundColor White
AfficherContrats
Attendre

Etape "1. Un client est unique" "Un client doit être unique (par son nom, son prénom et sa date de naissance)"
$doublon = @{ nom = "DUPONT"; prenom = "marie"; dateNaissance = "1990-04-12"; numeroPermis = "77XY11111"
    adresse = @{ rue = "1 rue Ailleurs"; codePostal = "13001"; ville = "Marseille" } }
Montrer "Créer « marie DUPONT », née le 1990-04-12 (autre casse, autre permis, autre adresse)" (Appeler POST "/api/v1/clients" $doublon) 409
Attendre

Etape "2. Un permis n'appartient qu'à un client" "Deux clients distincts ne peuvent pas avoir le même numéro de permis"
$memePermis = @{ nom = "Durand"; prenom = "Paul"; dateNaissance = "1980-01-01"; numeroPermis = "98 zx 76543"
    adresse = @{ rue = "1 rue Ailleurs"; codePostal = "13001"; ville = "Marseille" } }
Montrer "Créer Paul Durand avec le permis « 98 zx 76543 » (celui de Karim, saisi autrement)" (Appeler POST "/api/v1/clients" $memePermis) 409
Attendre

Etape "3. Un véhicule est unique" "Un véhicule doit être unique (par son numéro d'immatriculation)"
$memePlaque = @{ marque = "Citroën"; modele = "C3"; motorisation = "DIESEL"; couleur = "Noir"
    immatriculation = "ab 123 cd"; dateAcquisition = "2024-01-01" }
Montrer "Ajouter une Citroën C3 immatriculée « ab 123 cd » (la plaque de la Clio)" (Appeler POST "/api/v1/vehicules" $memePlaque) 409
Attendre

Etape "4. Un véhicule, un seul client à la fois" "Un véhicule ne peut être loué que par un seul client sur une période donnée"
$surLaClio = @{ clientId = $helene.id; vehiculeId = $clio.id; dateDebut = (Jour 1); dateFin = (Jour 4) }
Montrer "Hélène veut la Clio du $(Jour 1) au $(Jour 4) (Marie l'a jusqu'au $(Jour 2))" (Appeler POST "/api/v1/contrats" $surLaClio) 409
Attendre

Etape "5. Un client, plusieurs véhicules" "Un client peut louer plusieurs véhicules sur la même période"
$surLaYaris = @{ clientId = $marie.id; vehiculeId = $yaris.id; dateDebut = (Jour 1); dateFin = (Jour 4) }
Montrer "Marie, qui a déjà la Clio et la Peugeot, réserve aussi la Yaris du $(Jour 1) au $(Jour 4)" (Appeler POST "/api/v1/contrats" $surLaYaris) 201
Attendre

Etape "6. Panne d'un véhicule" "Si un véhicule est déclaré en panne, les contrats associés qui seraient en attente doivent être annulés automatiquement"
$panne = Appeler POST "/api/v1/vehicules/$($tesla.id)/panne"
Montrer "Déclarer la Tesla en panne (Karim l'avait réservée dans dix jours)" $panne 200
Write-Host "   Contrats annulés automatiquement : $(@($panne.Donnees.contratsAnnules).Count)" -ForegroundColor Gray
$surLaTesla = @{ clientId = $helene.id; vehiculeId = $tesla.id; dateDebut = (Jour 20); dateFin = (Jour 22) }
Montrer "Hélène veut louer la Tesla en panne" (Appeler POST "/api/v1/contrats" $surLaTesla) 422
Write-Host ""
AfficherContrats
Attendre

Etape "7. Le temps passe : trois jours plus tard" "Si un client ne ramène pas le véhicule avant la date de fin du contrat, le contrat doit passer au statut en retard. Si ce retard s'éternise et empêche le démarrage du contrat suivant, celui-ci doit passer au statut annulé"
$rapport = Appeler PUT "/api/v1/demo/horloge" @{ date = (Jour 3) }
Montrer "Avancer l'horloge au $(Jour 3) : Marie n'a pas rendu la Clio, que Karim devait prendre ce jour-là" $rapport 200
Write-Host "   Contrats démarrés      : $(@($rapport.Donnees.contratsDemarres).Count)" -ForegroundColor Gray
Write-Host "   Contrats en retard     : $(@($rapport.Donnees.contratsPassesEnRetard).Count)" -ForegroundColor Gray
Write-Host "   Contrats annulés       : $(@($rapport.Donnees.contratsAnnules).Count)" -ForegroundColor Gray
Write-Host ""
AfficherContrats
Attendre

Etape "8. Marie rend enfin la Clio"
$enRetard = (Appeler GET "/api/v1/contrats?etat=EN_RETARD").Donnees | Select-Object -First 1
Montrer "Enregistrer la restitution de la Clio" (Appeler POST "/api/v1/contrats/$($enRetard.id)/restitution") 200
Write-Host ""
AfficherContrats
Write-Host ""
AfficherVehicules
Attendre

Etape "9. Fin : retour à la vraie date"
Montrer "Remettre l'horloge à la date réelle" (Appeler DELETE "/api/v1/demo/horloge") 200

Write-Host ""
if ($anomalies -eq 0) {
    Write-Host " Scénario terminé : toutes les réponses sont conformes aux règles du sujet." -ForegroundColor Green
    exit 0
}
Write-Host " Scénario terminé avec $anomalies réponse(s) inattendue(s)." -ForegroundColor Red
exit 1
