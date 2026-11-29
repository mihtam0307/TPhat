#!/data/data/com.termux/files/usr/bin/bash
# Tải nhạc về dạng .ogg (Ogg Vorbis) để mod TPhat phát được trên launcher điện thoại.
# Dùng trong Termux:
#   tphat-dl.sh "tên bài hát"            # tìm trên YouTube, tải bài đầu tiên
#   tphat-dl.sh "https://youtu.be/xxxx"  # tải theo link
#   tphat-dl.sh --convert                # đổi mp3/m4a/flac/opus/webm trong thư mục nhạc sang .ogg
# Thư mục nhạc: biến TPHAT_DIR, mặc định ~/storage/shared/tphat_music (chạy termux-setup-storage một lần).
# Trong mod, thư mục này phải trùng "musicDir" trong config/tphat.json
# (hoặc đặt TPHAT_DIR = <thư mục game>/tphat_music nếu launcher cho phép truy cập).
set -u
DIR="${TPHAT_DIR:-$HOME/storage/shared/tphat_music}"

need() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Thiếu $1. Cài bằng:  pkg install -y python ffmpeg && pip install -U yt-dlp"
    exit 1
  }
}
need ffmpeg

mkdir -p "$DIR" || { echo "Không tạo được $DIR (đã chạy termux-setup-storage chưa?)"; exit 1; }

if [ "${1:-}" = "--convert" ]; then
  n=0
  shopt -s nullglob nocaseglob
  for f in "$DIR"/*.mp3 "$DIR"/*.m4a "$DIR"/*.flac "$DIR"/*.opus "$DIR"/*.webm "$DIR"/*.aac; do
    out="${f%.*}.ogg"
    [ -e "$out" ] && continue
    echo "Đổi: $(basename "$f")"
    ffmpeg -loglevel error -y -i "$f" -vn -c:a libvorbis -q:a 5 "$out" && n=$((n + 1))
  done
  echo "Xong, đã đổi $n file. Giữ lại file gốc, bạn có thể xoá nếu muốn."
  exit 0
fi

if [ $# -eq 0 ]; then
  sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'
  exit 1
fi
need yt-dlp

for q in "$@"; do
  case "$q" in
    http*) target="$q" ;;
    *) target="ytsearch1:$q" ;;
  esac
  echo "Đang tải: $q"
  yt-dlp -x --audio-format vorbis --audio-quality 5 --embed-metadata --no-playlist \
    --restrict-filenames -o "$DIR/%(artist,uploader)s - %(title)s.%(ext)s" "$target" \
    || echo "Lỗi khi tải: $q"
done
echo "Xong. Mở TPhat trong game -> tab Trong Máy."
