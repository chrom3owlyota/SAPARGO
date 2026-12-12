param(
    [string]$ServerHost = '95.85.47.136',
    [string]$ServerUser = 'yan'
)
$ErrorActionPreference = 'Stop'
$repository = 'chrom3owlyota/SAPARGO'
if ($ServerHost -notmatch '^[a-zA-Z0-9.-]+$' -or $ServerUser -ne 'yan') {
    throw 'This setup is intended for the SAPARGO server and user yan.'
}
foreach ($command in 'ssh.exe', 'scp.exe', 'ssh-keygen.exe', 'gh.exe') {
    if (-not (Get-Command $command -ErrorAction SilentlyContinue)) {
        throw "Missing $command. See docs/deploy.md before running setup."
    }
}
gh.exe auth status
if ($LASTEXITCODE -ne 0) { throw 'Run gh auth login, then retry setup.' }

$destination = "$ServerUser@$ServerHost"
$sshOptions = @('-o', 'BatchMode=yes', '-o', 'StrictHostKeyChecking=yes', '-o', 'ConnectTimeout=15')
ssh.exe @sshOptions $destination 'sudo -n true'
if ($LASTEXITCODE -ne 0) { throw 'Personal SSH access or passwordless sudo is not ready.' }

$sshFolder = Join-Path $env:USERPROFILE '.ssh'
New-Item -ItemType Directory -Path $sshFolder -Force | Out-Null
$keyPath = Join-Path $sshFolder 'sapargo_github_actions_ed25519'
if (-not (Test-Path -LiteralPath $keyPath)) {
    $processInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $processInfo.FileName = (Get-Command ssh-keygen.exe).Source
    $processInfo.Arguments = '-t ed25519 -f "' + $keyPath + '" -N "" -C sapargo-github-actions'
    $processInfo.UseShellExecute = $false
    $process = [System.Diagnostics.Process]::Start($processInfo)
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) { throw 'Could not create the dedicated CI key.' }
}
if (-not (Test-Path -LiteralPath "$keyPath.pub")) { throw 'CI public key is missing.' }

# Read the public host key over the already trusted personal SSH connection.
$hostKey = @(ssh.exe @sshOptions $destination 'cat /etc/ssh/ssh_host_ed25519_key.pub')
if ($LASTEXITCODE -ne 0) { throw 'Could not read the server host key.' }
$hostKeyParts = ($hostKey -join '').Trim() -split '\s+'
if ($hostKeyParts.Count -lt 2 -or $hostKeyParts[0] -ne 'ssh-ed25519') {
    throw 'Unexpected host key format.'
}
$knownHosts = "$ServerHost $($hostKeyParts[0]) $($hostKeyParts[1])"

# Keep deployments disabled until the server, key and repository settings are ready.
gh.exe variable set SAPARGO_DEPLOY_ENABLED --repo $repository --body false
if ($LASTEXITCODE -ne 0) { throw 'Could not configure repository variables.' }
$stage = '/home/yan/sapargo-ci-setup-' + [guid]::NewGuid().ToString('N')
ssh.exe @sshOptions $destination "umask 077; mkdir '$stage'"
if ($LASTEXITCODE -ne 0) { throw 'Could not create the setup directory.' }
try {
    $files = @('server-release.sh', 'read-release.py', 'Dockerfile.release', 'install-ci.sh') |
        ForEach-Object { Join-Path $PSScriptRoot $_ }
    scp.exe -B @sshOptions @files "${destination}:$stage/"
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy deployment scripts.' }
    scp.exe -B @sshOptions "$keyPath.pub" "${destination}:$stage/ci-deploy.pub"
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy the public key.' }
    ssh.exe @sshOptions $destination "cd '$stage' && sed -i 's/\r$//' *.sh && bash install-ci.sh"
    if ($LASTEXITCODE -ne 0) { throw 'Server setup failed.' }
} finally {
    ssh.exe @sshOptions $destination "rm -rf -- '$stage'"
}

ssh.exe @sshOptions -i $keyPath -o IdentitiesOnly=yes $destination check
if ($LASTEXITCODE -ne 0) { throw 'The dedicated CI key did not pass the access check.' }
ssh.exe @sshOptions -i $keyPath -o IdentitiesOnly=yes $destination whoami
if ($LASTEXITCODE -eq 0) { throw 'The CI key unexpectedly permits arbitrary commands.' }

# Secret contents go to gh through stdin, never through command arguments or logs.
[System.IO.File]::ReadAllText($keyPath) | gh.exe secret set SAPARGO_DEPLOY_KEY --repo $repository
if ($LASTEXITCODE -ne 0) { throw 'Could not save the deployment key in GitHub Secrets.' }
$knownHosts | gh.exe secret set SAPARGO_KNOWN_HOSTS --repo $repository
if ($LASTEXITCODE -ne 0) { throw 'Could not save the trusted host key.' }
gh.exe variable set SAPARGO_SSH_HOST --repo $repository --body $ServerHost
if ($LASTEXITCODE -ne 0) { throw 'Could not save the server host.' }
gh.exe variable set SAPARGO_SSH_USER --repo $repository --body $ServerUser
if ($LASTEXITCODE -ne 0) { throw 'Could not save the server user.' }
gh.exe variable set SAPARGO_DEPLOY_ENABLED --repo $repository --body true
if ($LASTEXITCODE -ne 0) { throw 'Could not enable deployments.' }
Write-Host 'CI_SETUP_OK. The next successful main build can deploy automatically.'
