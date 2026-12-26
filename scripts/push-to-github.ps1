# Быстрая загрузка проекта RealLyVisuals на GitHub и запуск сборки.
# Использование (из папки RealLyVisuals):
#   .\scripts\push-to-github.ps1 -RepoUrl https://github.com/ваш-ник/RealLyVisuals.git -Tag v1.0.0
param(
    [Parameter(Mandatory = $true)] [string]$RepoUrl,
    [string]$Tag = "v1.0.0",
    [string]$Branch = "main",
    [string]$CommitMessage = "RealLyVisuals: launcher + client 1.21.11"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    Write-Host "git не найден — установите Git for Windows: https://git-scm.com/download/win"
    exit 1
}

if (-not (Test-Path (Join-Path $root ".git"))) {
    git init
    git branch -M $Branch
}

# Не даём случайно закоммитить локальные сборки и кеши
if (Test-Path (Join-Path $root ".gitignore")) {
    $ignored = Get-Content (Join-Path $root ".gitignore") -Raw
    if ($ignored -notmatch "dist/") { Add-Content (Join-Path $root ".gitignore") "`ndist/`nrelease/" }
}

git add .
git -c user.name="RealLyVisuals" -c user.email="realvisuals@users.noreply.github.com" commit -m $CommitMessage
if ($LASTEXITCODE -ne 0) { Write-Host "Нечего коммитить или коммит не удался — продолжаю." }

$remotes = git remote
if ($remotes -contains "origin") {
    git remote set-url origin $RepoUrl
} else {
    git remote add origin $RepoUrl
}
git push -u origin $Branch

if ($Tag -ne "") {
    git tag -f $Tag
    git push origin $Tag --force
    Write-Host ""
    Write-Host "Тег $Tag отправлен. GitHub Actions запустит сборку:"
    Write-Host "  https://github.com/<owner>/<repo>/actions"
    Write-Host "После сборки скачайте MukhosranskLauncher.exe из раздела Releases вашего репозитория."
}
