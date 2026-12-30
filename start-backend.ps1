# Starts the Spring Boot HMS Backend against local MySQL
# Set your MySQL root password before running:
#   $env:DB_PASSWORD="your_mysql_password"

$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
$mvn = "C:\Users\saith\.m2\wrapper\dists\apache-maven-3.9.16-bin\5grr65jo27hi51sujmtcldfovl\apache-maven-3.9.16\bin\mvn.cmd"

if (-not (Test-Path $mvn)) {
    $mvn = "mvn"
}

Set-Location "$PSScriptRoot\backend"
Write-Host "Starting MedCore HMS Backend on http://localhost:8080 (MySQL hms_db)..." -ForegroundColor Cyan
& $mvn spring-boot:run
