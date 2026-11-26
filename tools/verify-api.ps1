# Verify Bilibili API + WBI signing (ASCII only, works with Windows PowerShell 5.1)
$ErrorActionPreference = 'Stop'

$UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36'
$Headers = @{ 'User-Agent' = $UA; 'Referer' = 'https://www.bilibili.com'; 'Accept' = 'application/json' }

function Encode-UriComponent([string]$s) {
    $sb = [System.Text.StringBuilder]::new()
    foreach ($b in [System.Text.Encoding]::UTF8.GetBytes($s)) {
        $c = [int]$b
        $keep = (($c -ge 65) -and ($c -le 90)) -or (($c -ge 97) -and ($c -le 122)) -or
        (($c -ge 48) -and ($c -le 57)) -or ($c -eq 45) -or ($c -eq 46) -or ($c -eq 95) -or
        ($c -eq 33) -or ($c -eq 126) -or ($c -eq 42) -or ($c -eq 39) -or ($c -eq 40) -or ($c -eq 41)
        if ($keep) { [void]$sb.Append([char]$c) } else { [void]$sb.Append('%' + $c.ToString('X2')) }
    }
    return $sb.ToString()
}

function Get-Md5([string]$s) {
    $md5 = [System.Security.Cryptography.MD5]::Create()
    $hash = $md5.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($s))
    return (($hash | ForEach-Object { $_.ToString('x2') }) -join '')
}

$MIXIN_TAB = @(46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
    33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
    61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11,
    36, 20, 34, 44, 52)

function Get-WbiQuery([hashtable]$params, [string]$imgKey, [string]$subKey) {
    $raw = $imgKey + $subKey
    $mixin = -join ($MIXIN_TAB[0..31] | ForEach-Object { $raw[$_] })
    $params['wts'] = [string][DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $pairs = foreach ($k in ($params.Keys | Sort-Object)) {
        $v = ([string]$params[$k]) -replace "[!'()*]", ''
        "$(Encode-UriComponent $k)=$(Encode-UriComponent $v)"
    }
    $query = $pairs -join '&'
    return "$query&w_rid=$(Get-Md5 ($query + $mixin))"
}

# Official doc test vector
$rawKeys = '7cd084941338484aae1ad9425b84077c' + '4932caff0ff746eab6f01bf08b70ac45'
$mixinTest = -join ($MIXIN_TAB[0..31] | ForEach-Object { $rawKeys[$_] })
Write-Host "mixin_key = $mixinTest (expect ea1db124af3c7062474693fa704f4ff8)"
$testQuery = 'bar=514&foo=114&wts=1702204169&zab=1919810'
Write-Host "w_rid     = $(Get-Md5 ($testQuery + 'ea1db124af3c7062474693fa704f4ff8')) (expect 8f6f2b5b3d485fe1886cec6a0be8c5d4)"

Write-Host ""
Write-Host "== 1. nav -> wbi keys =="
$nav = Invoke-RestMethod -Uri 'https://api.bilibili.com/x/web-interface/nav' -Headers $Headers
$imgUrl = $nav.data.wbi_img.img_url
$subUrl = $nav.data.wbi_img.sub_url
$imgKey = $imgUrl.Substring($imgUrl.LastIndexOf('/') + 1).Split('.')[0]
$subKey = $subUrl.Substring($subUrl.LastIndexOf('/') + 1).Split('.')[0]
Write-Host "img_key=$imgKey sub_key=$subKey"

Write-Host ""
Write-Host "== 2. WBI search =="
$q = Get-WbiQuery @{ search_type = 'video'; keyword = 'Taylor Swift'; page = '1'; page_size = '5' } $imgKey $subKey
$search = Invoke-RestMethod -Uri "https://api.bilibili.com/x/web-interface/wbi/search/type?$q" -Headers $Headers
Write-Host "code=$($search.code) results=$($search.data.result.Count)"
$first = $search.data.result[0]
Write-Host "first: bvid=$($first.bvid) title=$($first.title)"

Write-Host ""
Write-Host "== 3. view -> cid =="
$view = Invoke-RestMethod -Uri "https://api.bilibili.com/x/web-interface/view?bvid=$($first.bvid)" -Headers $Headers
$cid = $view.data.cid
Write-Host "code=$($view.code) title=$($view.data.title) cid=$cid duration=$($view.data.duration)"

Write-Host ""
Write-Host "== 4. DASH playurl (audio / flac) =="
$p = Get-WbiQuery @{ bvid = $first.bvid; cid = [string]$cid; fnval = '4048'; fnver = '0'; fourk = '1'; qn = '127' } $imgKey $subKey
$play = Invoke-RestMethod -Uri "https://api.bilibili.com/x/player/wbi/playurl?$p" -Headers $Headers
Write-Host "code=$($play.code) message=$($play.message)"
if ($play.code -eq 0) {
    $audios = $play.data.dash.audio
    $ids = ($audios | ForEach-Object { $_.id }) -join ', '
    Write-Host "audio ids: $ids"
    $hasFlac = $null -ne $play.data.dash.flac
    $hasDolby = $null -ne $play.data.dash.dolby.audio
    Write-Host "flac=$hasFlac dolby=$hasDolby"
    Write-Host "dash duration=$($play.data.dash.duration)s"
}

Write-Host ""
Write-Host "== 5. subtitle (lyrics) =="
$s = Get-WbiQuery @{ bvid = $first.bvid; cid = [string]$cid } $imgKey $subKey
$sub = Invoke-RestMethod -Uri "https://api.bilibili.com/x/player/wbi/v2?$s" -Headers $Headers
Write-Host "code=$($sub.code) subtitles=$($sub.data.subtitle.subtitles.Count)"
if ($sub.data.subtitle.subtitles.Count -gt 0) {
    Write-Host "lan=$($sub.data.subtitle.subtitles[0].lan) url=$($sub.data.subtitle.subtitles[0].subtitle_url)"
}

Write-Host ""
Write-Host "== 6. ranking -> season archives =="
$rank = Invoke-RestMethod -Uri 'https://api.bilibili.com/x/web-interface/ranking/v2?rid=3&type=all' -Headers $Headers
Write-Host "ranking code=$($rank.code) size=$($rank.data.list.Count)"
$withSeason = $rank.data.list | Where-Object { $_.ugc_season } | Select-Object -First 1
if ($withSeason) {
    $mid = $withSeason.ugc_season.mid
    $sid = $withSeason.ugc_season.id
    Write-Host "season mid=$mid sid=$sid"
    try {
        $arch = Invoke-RestMethod -Uri "https://api.bilibili.com/x/polymer/web-space/seasons_archives_list?mid=$mid&season_id=$sid&sort_reverse=false&page_num=1&page_size=30" -Headers $Headers
        $n = 0
        if ($arch.data.archives) { $n = $arch.data.archives.Count }
        Write-Host "plain code=$($arch.code) archives=$n"
    } catch { Write-Host "plain failed: $($_.Exception.Message)" }
    try {
        $sq = Get-WbiQuery @{ mid = "$mid"; season_id = "$sid"; sort_reverse = 'false'; page_num = '1'; page_size = '30' } $imgKey $subKey
        $arch2 = Invoke-RestMethod -Uri "https://api.bilibili.com/x/polymer/web-space/seasons_archives_list?$sq" -Headers $Headers
        $n2 = 0
        if ($arch2.data.archives) { $n2 = $arch2.data.archives.Count }
        Write-Host "signed code=$($arch2.code) archives=$n2"
    } catch { Write-Host "signed failed: $($_.Exception.Message)" }
} else {
    Write-Host "no ugc_season found in ranking"
}
