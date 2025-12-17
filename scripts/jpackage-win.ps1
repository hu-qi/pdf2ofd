Param(
  [string]$AppName = "PDF2OFD",
  [string]$Vendor = "huqi",
  [string]$Version = "0.1.1",
  [string]$MainJar = "target/pdf2ofd-0.1.0.jar",
  [string]$MainClass = "com.vibe.pdf2ofd.Launcher",
  [string]$IconIco = "src/main/resources/icon.ico"
)

if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
  Write-Error "jpackage not found. Please install JDK 17+ and ensure jpackage is in PATH."
  exit 1
}

# 移除旧的输出目录以确保干净构建
if (Test-Path "target/installer/PDF2OFD") {
    Remove-Item -Recurse -Force "target/installer/PDF2OFD"
}

$jpackageArgs = @(
  "--name", $AppName,
  "--app-version", $Version,
  "--vendor", $Vendor,
  "--type", "app-image",
  "--input", "target",
  "--dest", "target/installer",
  "--main-jar", (Split-Path -Leaf $MainJar),
  "--main-class", $MainClass,
  "--java-options", "-Xmx1024m"
)

if (Test-Path $IconIco) {
  $jpackageArgs += @("--icon", $IconIco)
}

Write-Host "Running jpackage to create Portable App (Green Version)..."
jpackage @jpackageArgs

Write-Host "Done!"
Write-Host "Portable App location: target/installer/PDF2OFD/PDF2OFD.exe"
Write-Host "You can run it directly without installation."
