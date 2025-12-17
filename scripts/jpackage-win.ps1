Param(
  [string]$AppName = "PDF2OFD",
  [string]$Vendor = "Vibe Coding",
  [string]$Version = "0.1.0",
  [string]$MainJar = "target/pdf2ofd-0.1.0.jar",
  [string]$MainClass = "com.vibe.pdf2ofd.App",
  [string]$IconIco = "src/main/resources/icon.ico"
)

if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
  Write-Error "jpackage not found. Please install JDK 17+ and ensure jpackage is in PATH."
  exit 1
}

$jpackageArgs = @(
  "--name", $AppName,
  "--app-version", $Version,
  "--vendor", $Vendor,
  "--type", "exe",
  "--input", "target",
  "--dest", "target/installer",
  "--main-jar", (Split-Path -Leaf $MainJar),
  "--main-class", $MainClass,
  "--java-options", "-Xmx1024m"
)

if (Test-Path $IconIco) {
  $jpackageArgs += @("--icon", $IconIco)
}

Write-Host "Running jpackage to create Windows installer..."
jpackage @jpackageArgs
