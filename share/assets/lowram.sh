#!/system/bin/sh
# Optional Low-RAM Guard for Voice Only (strictly opt-in, disabled by default).
# Gently trims only idle cached background apps (`am kill-all` + `am send-trim-memory`)
# when free RAM drops low, preventing Android's OOM killer from terminating the audio filter
# on 1.5-2 GB TVs. Never monitors apps, never changes system settings, never force-stops apps.

TAG=VoiceOnlyLowRam
D=/data/local/tmp
PIDF=$D/.voiceonly-lowram.pid
MEM_NEXT=0; LOW=0; FAILS=0

say() { /system/bin/log -t $TAG "$*"; }
now() { cut -d. -f1 /proc/uptime; }

mem_kb() {
    while read -r k v _; do
        if [ "$k" = "$1:" ]; then
            echo "${v:-0}"
            return 0
        fi
    done < /proc/meminfo
    echo 0
}

TOTAL_KB=$(mem_kb MemTotal)
TOTAL_MB=$((TOTAL_KB / 1024))
AVAIL_KB=$(mem_kb MemAvailable)
if [ "$AVAIL_KB" -gt 0 ] && [ "$AVAIL_KB" -le "$TOTAL_KB" ]; then
    MEMKEY=MemAvailable
    [ "$TOTAL_MB" -ge 1800 ] && MEM_LOW=340 || MEM_LOW=300
else
    MEMKEY=MemFree; MEM_LOW=70
fi
free_mb() { echo $(( $(mem_kb "$MEMKEY") / 1024 )); }
swap_total_mb() { echo $(( $(mem_kb SwapTotal) / 1024 )); }
swap_used_mb() {
    t=$(mem_kb SwapTotal)
    f=$(mem_kb SwapFree)
    [ "$t" -gt "$f" ] && echo $(( (t - f) / 1024 )) || echo 0
}

clean() {
    B=$(free_mb)
    am kill-all >/dev/null 2>&1
    for PKG in com.google.android.gms com.android.systemui; do
        for P in $(pidof "$PKG" 2>/dev/null); do
            am send-trim-memory "$P" COMPLETE >/dev/null 2>&1
        done
    done
    sleep 8
    A=$(free_mb)
    G=$((A - B))
    say "low-ram trim ($1): free $B -> $A MB (+$G)"
    if [ "$G" -lt 40 ]; then
        FAILS=$((FAILS + 1)); [ $FAILS -gt 3 ] && FAILS=3
        MEM_NEXT=$(($(now) + 600 * (1 << FAILS)))
    else
        FAILS=0
        MEM_NEXT=$(($(now) + 600))
    fi
}

for DPROC in /proc/[0-9]*; do
    P="${DPROC#/proc/}"
    [ "$P" = "$$" ] || [ "$P" = "$PPID" ] && continue
    CMD=$(tr '\0' ' ' < "$DPROC/cmdline" 2>/dev/null)
    case "$CMD" in
        "sh $D/voiceonly-lowram.sh"*|"/system/bin/sh $D/voiceonly-lowram.sh"*)
            kill "$P" 2>/dev/null
            ;;
    esac
done
echo $$ > $PIDF
trap '[ "$(cat $PIDF 2>/dev/null)" = "$$" ] && rm -f $PIDF; exit 0' TERM INT HUP EXIT

say "started (pid $$)"
while true; do
    T=$(now)
    if [ "$T" -ge "$MEM_NEXT" ]; then
        ST=$(swap_total_mb)
        if [ "$ST" -le 0 ]; then
            SWAP_OK=1
        else
            SG=$((ST / 2))
            [ "$SG" -gt 200 ] && SG=200
            [ "$(swap_used_mb)" -ge "$SG" ] && SWAP_OK=1 || SWAP_OK=0
        fi
        if [ "$(free_mb)" -lt "$MEM_LOW" ] && [ "$SWAP_OK" -eq 1 ]; then
            LOW=$((LOW + 1))
        else
            LOW=0
        fi
        if [ "$LOW" -ge 2 ]; then
            LOW=0
            clean "low memory"
        fi
    fi
    sleep 15
done
