$ErrorActionPreference = "Stop"
$Root = Resolve-Path "$PSScriptRoot\.."
$Work = Join-Path $env:TEMP "creepass-crypto-self-check"
Remove-Item $Work -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $Work | Out-Null
kotlinc `
  "$Root\app\src\main\java\com\razyntha\creepass\core\crypto\CryptoEngine.kt" `
  "$Root\app\src\main\java\com\razyntha\creepass\core\crypto\PasswordGenerator.kt" `
  "$Root\tools\CryptoSelfCheck.kt" `
  -include-runtime -d "$Work\selfcheck.jar"
java -jar "$Work\selfcheck.jar"
