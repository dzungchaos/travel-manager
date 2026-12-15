# Installs whatever this pipeline needs that is missing on this Windows machine. Safe to re-run.
#
#   powershell -ExecutionPolicy Bypass -File pipeline\bootstrap.ps1 [-Agents claude,codex,gemini,opencode] [-WithRea] [-NoLsp] [-NoCodeGraph] [-Ci]
#
#   -Agents       AI coding tools to install and wire up (default: claude)
#   -WithRea      also set up REA (reverse engineering) for those tools, for products where you only have a build
#   -NoLsp        skip language servers (Java/TypeScript code intelligence)
#   -NoCodeGraph  skip CodeGraph (code knowledge graph)
#   -Ci           only the build/scan tools
#
# No administrator rights needed. Uses winget for Git if it is missing.
param(
  [string[]]$Agents = @('claude'),
  [switch]$WithRea,
  [switch]$NoLsp,
  [switch]$NoCodeGraph,
  [switch]$Ci
)
$ErrorActionPreference = 'Continue'
Set-Location (Split-Path -Parent $PSScriptRoot)
# This shell's PATH and JAVA_HOME, before this script puts mise's tools first (checked below, with
# the ones Windows stores for new terminals).
$StartPath = $env:Path
$StartJavaHome = $env:JAVA_HOME

# CodeGraph is installed by mise, which checks the download against the release's checksums and its
# GitHub build attestation. Exact version, at least two weeks old; keep it equal to bootstrap.sh.
$CodeGraphVersion = '1.6.5'

# Accept both "-Agents claude,codex" and "-Agents 'claude,codex'"
$Agents = @($Agents | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
if ($Ci) { $Agents = @(); $NoLsp = $true; $NoCodeGraph = $true; $WithRea = $false }

$script:Done = @()
$script:Todo = @()
function Ok($m)   { $script:Done += $m; Write-Host "  [ok] $m" -ForegroundColor Green }
function Todo($m) { $script:Todo += $m; Write-Host "  [todo] $m" -ForegroundColor Yellow }
function Step($m) { Write-Host "`n==> $m" -ForegroundColor Cyan }
function Has($c)  { [bool](Get-Command $c -ErrorAction SilentlyContinue) }
function Wants($a) { $Agents -contains $a }
function Add-ToPath($dir) {
  if ((Test-Path $dir) -and -not (($env:Path -split ';') -contains $dir)) { $env:Path = "$dir;$env:Path" }
}

$LocalBin = Join-Path $HOME '.local\bin'
New-Item -ItemType Directory -Force -Path $LocalBin | Out-Null
Add-ToPath $LocalBin

# ---------------------------------------------------------------------------
Step 'Git (and Git Bash, which runs the pipeline scripts)'
if (-not (Has git)) {
  if (Has winget) {
    winget install --id Git.Git -e --source winget --accept-package-agreements --accept-source-agreements
    Add-ToPath 'C:\Program Files\Git\cmd'
  }
}
if (Has git) { Ok 'git' } else { Todo 'Git for Windows: https://git-scm.com/downloads/win' }

# ---------------------------------------------------------------------------
Step 'mise (installs Java, Node, Python, scanners and CLIs at the versions in mise.toml)'
if (-not (Has mise)) {
  $env:MISE_INSTALL_SHIMS_PATH = '1'   # also puts mise shims on your user PATH
  Invoke-RestMethod https://mise.run/powershell | Invoke-Expression
  Add-ToPath $LocalBin
}
if (-not (Has mise)) {
  Todo 'mise: installation failed. See https://mise.jdx.dev/installing-mise.html'
  $script:Todo | ForEach-Object { Write-Host "  - $_" }
  exit 1
}
Ok "mise $(mise --version | Select-Object -First 1)"
mise trust 2>$null | Out-Null
mise install
if ($LASTEXITCODE -eq 0) { Ok 'tools from mise.toml' } else { Todo "some tools in mise.toml failed to install: run 'mise install' to see which" }
mise bin-paths 2>$null | ForEach-Object { Add-ToPath $_ }

# Windows puts the system PATH before the user PATH that holds mise's shims, so a Node or JDK
# installed system-wide wins in new terminals (and in what `mise exec` starts), and a JAVA_HOME
# steers mvnw and gradlew: apps would build and test with other versions than mise.toml's.
# New terminals get the PATH and JAVA_HOME stored in Windows' settings; a terminal inside an app or
# editor may hold an older copy, so both are checked. Keep in step with bootstrap.sh.
function Get-ToolVersion($tool, [string[]]$cmd) {
  $exe, $rest = $cmd
  if ($tool -eq 'node') { return "$(& $exe @rest --version 2>$null | Select-Object -First 1)" }
  $out = & $exe @rest -version 2>&1 | ForEach-Object { "$_" }
  if ("$out" -match 'version "([^"]+)"') { return $Matches[1] }
  return ''
}
function Get-StoredEnv($name) { # the system and user values: PATH joins them, a user value wins otherwise
  $values = @('Machine', 'User') | ForEach-Object { [Environment]::GetEnvironmentVariable($name, $_) } | Where-Object { $_ }
  if ($name -eq 'Path') { return ($values -join ';') }
  return ($values | Select-Object -Last 1)
}
if (-not $Ci) {
  Step 'Node and Java in new terminals'
  $stray = $false
  $javaPinned = ''
  $paths = @($StartPath, (Get-StoredEnv 'Path')) | Where-Object { $_ } | Sort-Object -Unique
  foreach ($tool in @('node', 'java')) {
    $pinned = Get-ToolVersion $tool @('mise', 'exec', '--', $tool)
    if ($tool -eq 'java') { $javaPinned = $pinned }
    if (-not $pinned) { continue }
    $pathNow = $env:Path
    $found = foreach ($p in $paths) {
      $env:Path = $p
      Get-Command $tool -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1 | ForEach-Object { $_.Source }
    }
    $env:Path = $pathNow
    foreach ($exe in ($found | Sort-Object -Unique)) {
      $foundVersion = Get-ToolVersion $tool @($exe)
      if ($foundVersion -eq $pinned) { continue }
      if (-not $foundVersion) { $foundVersion = 'unknown version' }
      Todo "${tool}: new terminals run $exe ($foundVersion), not $pinned from mise.toml. Uninstall it, or remove its folder from the system PATH (needs admin) and open a new terminal"
      $stray = $true
    }
  }
  $javaHomes = @($StartJavaHome, (Get-StoredEnv 'JAVA_HOME')) | Where-Object { $_ } | ForEach-Object { $_.TrimEnd('\') } | Sort-Object -Unique
  foreach ($javaHome in $javaHomes) {
    if (-not $javaPinned) { break }
    $foundVersion = Get-ToolVersion 'java' @(Join-Path $javaHome 'bin\java.exe')
    if ($foundVersion -ne $javaPinned) {
      if (-not $foundVersion) { $foundVersion = 'unknown version' }
      Todo "JAVA_HOME is $javaHome ($foundVersion), not Java $javaPinned from mise.toml, and mvnw and gradlew use it. Delete the JAVA_HOME environment variable (a system one needs admin)"
      $stray = $true
    }
  }
  if ($stray) { Write-Host '  note: until then, run app commands as: $env:MISE_ACTIVATE_AGGRESSIVE=1; mise exec -- npm test' }
  else { Ok "no other Node, Java or JAVA_HOME comes before mise's" }
}

# ---------------------------------------------------------------------------
Step 'Docker (image builds, Testcontainers)'
if (Has docker) { Ok 'docker' } else { Todo 'Docker Desktop: https://www.docker.com/products/docker-desktop/' }

function Npm-Global([string[]]$pkgs) {
  mise exec -- npm install -g @pkgs | Out-Null
  mise reshim 2>$null | Out-Null
  mise bin-paths 2>$null | ForEach-Object { Add-ToPath $_ }
}

# ---------------------------------------------------------------------------
if ($Agents.Count -gt 0) {
  Step "AI coding tools: $($Agents -join ', ')"
  if (Wants 'claude') {
    if (-not (Has claude)) { Invoke-RestMethod https://claude.ai/install.ps1 | Invoke-Expression; Add-ToPath $LocalBin }
    if (Has claude) { Ok 'Claude Code' } else { Todo 'Claude Code: https://code.claude.com/docs/en/setup' }
  }
  if (Wants 'codex') {
    if (-not (Has codex)) { Npm-Global @('@openai/codex') }
    if (Has codex) { Ok 'Codex CLI' } else { Todo 'Codex CLI: npm install -g @openai/codex' }
  }
  if (Wants 'gemini') {
    if (-not (Has gemini)) { Npm-Global @('@google/gemini-cli') }
    if (Has gemini) { Ok 'Gemini CLI' } else { Todo 'Gemini CLI: npm install -g @google/gemini-cli' }
  }
  if (Wants 'opencode') {
    if (-not (Has opencode)) { Npm-Global @('opencode-ai') }
    if (Has opencode) { Ok 'OpenCode' } else { Todo 'OpenCode: npm install -g opencode-ai' }
  }

  Step 'Superpowers (workflow skills)'
  if ((Wants 'claude') -and (Has claude)) {
    claude plugin install superpowers@claude-plugins-official --scope project | Out-Null
    if ($LASTEXITCODE -eq 0) { Ok 'Superpowers for Claude Code' } else { Todo 'Superpowers for Claude Code: inside claude run /plugin install superpowers@claude-plugins-official' }
  }
  if ((Wants 'gemini') -and (Has gemini)) {
    gemini extensions install https://github.com/obra/superpowers | Out-Null
    if ($LASTEXITCODE -eq 0) { Ok 'Superpowers for Gemini CLI' } else { Todo 'Superpowers for Gemini CLI: gemini extensions install https://github.com/obra/superpowers' }
  }
  if (Wants 'codex') { Todo "Superpowers for Codex: in codex run /plugins, search 'superpowers', Install (see ai\TOOLS.md)" }
  if (Wants 'opencode') { Todo 'Superpowers for OpenCode: see ai\TOOLS.md' }
}

# ---------------------------------------------------------------------------
if (-not $NoLsp) {
  Step 'Language servers (code intelligence: go-to-definition, find references, errors after each edit)'
  if (-not (Has typescript-language-server)) { Npm-Global @('typescript-language-server', 'typescript') }
  if (Has typescript-language-server) { Ok 'typescript-language-server' } else { Todo 'typescript-language-server: npm install -g typescript-language-server typescript' }

  if (-not (Has jdtls)) {
    $dest = Join-Path $HOME '.local\share\jdtls'
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    $tgz = Join-Path $env:TEMP 'jdtls-latest.tar.gz'
    try {
      Invoke-WebRequest -UseBasicParsing https://download.eclipse.org/jdtls/snapshots/jdt-language-server-latest.tar.gz -OutFile $tgz
      tar -xzf $tgz -C $dest
      # A wrapper without the "pause" that the bundled jdtls.bat has.
      Set-Content -Path (Join-Path $LocalBin 'jdtls.cmd') -Encoding ASCII -Value "@python `"$dest\bin\jdtls`" %*"
    } catch { }
  }
  if (Has jdtls) { Ok 'jdtls (Java language server; uses python from mise)' } else { Todo 'jdtls: see https://github.com/eclipse-jdtls/eclipse.jdt.ls#installation' }

  if ((Wants 'claude') -and (Has claude)) {
    foreach ($plugin in @('jdtls-lsp', 'typescript-lsp')) {
      claude plugin install "$plugin@claude-plugins-official" --scope project | Out-Null
      if ($LASTEXITCODE -eq 0) { Ok "Claude Code plugin $plugin" } else { Todo "Claude Code plugin ${plugin}: inside claude run /plugin install $plugin@claude-plugins-official" }
    }
  }
}

# ---------------------------------------------------------------------------
if (-not $NoCodeGraph) {
  Step 'CodeGraph (code knowledge graph for AI agents)'
  if (-not (Has codegraph)) {
    # -g: the MCP entries CodeGraph writes for your AI tools run a plain "codegraph".
    mise use -g "aqua:colbymchenry/codegraph@$CodeGraphVersion"
    mise bin-paths 2>$null | ForEach-Object { Add-ToPath $_ }
  }
  if (Has codegraph) {
    Ok 'codegraph'
    codegraph install --target=auto --location=global --yes | Out-Null
    if ($LASTEXITCODE -eq 0) { Ok 'CodeGraph wired into your AI tools' } else { Todo "codegraph install: run 'codegraph install' and follow the prompts" }
    codegraph init --yes | Out-Null
    if ($LASTEXITCODE -eq 0) { Ok 'CodeGraph index for this project (.codegraph\)' } else { Todo 'codegraph init: run it in this folder' }
  } else {
    Todo 'codegraph: open a new terminal and run this script again, or see https://github.com/colbymchenry/codegraph'
  }
}

# ---------------------------------------------------------------------------
if ($WithRea -and $Agents.Count -gt 0) {
  Step 'REA (reverse engineering, to understand products you only have a build of)'
  $clientIds = @{ claude = 'claude_code'; codex = 'codex'; gemini = 'gemini_cli'; opencode = 'opencode' }
  $reaArgs = @()
  foreach ($a in $Agents) { if ($clientIds.ContainsKey($a)) { $reaArgs += @('--client', $clientIds[$a]) } }
  # REA asks to be set up from a trusted folder outside the projects it will analyze.
  Push-Location $HOME
  mise exec node@24 -- npx -y rea-agents@latest setup @reaArgs --yes
  $reaExit = $LASTEXITCODE
  Pop-Location
  if ($reaExit -eq 0) { Ok "REA connected to: $($Agents -join ', ') (restart those tools)" } else { Todo "REA: run 'npx rea-agents@latest setup' from your home folder and follow the prompts" }
  Write-Host '  note: JavaScript, web, .NET and Android analysis work now. Native binaries also need Ghidra (free),'
  Write-Host '        IDA, Hopper or Kuna: https://rea.tools/get-started/  Java JARs use JADX via mise (see ai\agents\build-analyst.md).'
}

# ---------------------------------------------------------------------------
if (-not $Ci -and (Has git)) {
  git rev-parse --git-dir 2>$null | Out-Null
  if ($LASTEXITCODE -eq 0) {
    Step 'Git hooks'
    git config core.hooksPath .githooks
    Ok 'protected-path pre-commit hook enabled'
  }
}

Write-Host "`nDone." -ForegroundColor White
if ($script:Done.Count) { Write-Host 'Installed / found:'; $script:Done | ForEach-Object { Write-Host "  - $_" } }
if ($script:Todo.Count) {
  Write-Host "`nStill to do by hand:" -ForegroundColor Yellow
  $script:Todo | ForEach-Object { Write-Host "  - $_" }
  exit 1
}
Write-Host 'Open a new terminal so PATH changes take effect.'
