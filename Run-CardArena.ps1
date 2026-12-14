$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$frontendPath = Join-Path $projectRoot 'frontend'

$javaHomePath = $env:JAVA_HOME
if (-not $javaHomePath -or -not (Test-Path (Join-Path $javaHomePath 'bin\javac.exe'))) {
    $installedJdk = Get-ChildItem 'C:\Program Files\Java\jdk*' -Directory -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if ($installedJdk) {
        $javaHomePath = $installedJdk.FullName
    }
}
if ($javaHomePath -and (Test-Path (Join-Path $javaHomePath 'bin\javac.exe'))) {
    $env:JAVA_HOME = $javaHomePath
    $env:PATH = "$javaHomePath\bin;$env:PATH"
}

Push-Location $frontendPath
try {
    if (-not (Test-Path (Join-Path $frontendPath 'node_modules'))) {
        npm ci
        if ($LASTEXITCODE -ne 0) {
            throw 'Cài thư viện frontend thất bại.'
        }
    }

    npm run build -- --outDir ../src/main/resources/static --emptyOutDir
    if ($LASTEXITCODE -ne 0) {
        throw 'Build frontend thất bại.'
    }
}
finally {
    Pop-Location
}

Push-Location $projectRoot
try {
    & (Join-Path $projectRoot 'mvnw.cmd') spring-boot:run
    if ($LASTEXITCODE -ne 0) {
        throw 'Khởi chạy backend thất bại.'
    }
}
finally {
    Pop-Location
}
