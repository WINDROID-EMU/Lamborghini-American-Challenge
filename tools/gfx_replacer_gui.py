#!/usr/bin/env python3
"""
GUI gráfica para substituir gráficos do Lamborghini American SNES Recomp:
1) Tela de título do Launcher (Desktop + Android) -> boxart.tga
2) Tiles gráficos da ROM SNES (4bpp / 2bpp planar) com preview e exportação
3) Botão integrado para recompilar o APK e instalar via ADB
"""

import os
import subprocess
import tkinter as tk
from tkinter import filedialog, messagebox, ttk
from PIL import Image, ImageTk

PROJECT_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
DEFAULT_ROM = os.path.abspath(os.path.join(PROJECT_ROOT, "..", "LA.smc"))


def encode_snes_tile_4bpp(pixels_8x8):
    """Codifica um bloco 8x8 (índices 0..15) em 32 bytes SNES 4bpp planar."""
    out = bytearray(32)
    for y in range(8):
        bp0 = bp1 = bp2 = bp3 = 0
        for x in range(8):
            c = pixels_8x8[y * 8 + x] & 0x0F
            bit = 7 - x
            bp0 |= ((c >> 0) & 1) << bit
            bp1 |= ((c >> 1) & 1) << bit
            bp2 |= ((c >> 2) & 1) << bit
            bp3 |= ((c >> 3) & 1) << bit
        out[y * 2] = bp0
        out[y * 2 + 1] = bp1
        out[16 + y * 2] = bp2
        out[16 + y * 2 + 1] = bp3
    return out


def decode_snes_tile_4bpp(data, offset):
    """Decodifica 32 bytes SNES 4bpp planar em 64 índices (0..15)."""
    pixels = [0] * 64
    for y in range(8):
        bp0 = data[offset + y * 2]
        bp1 = data[offset + y * 2 + 1]
        bp2 = data[offset + 16 + y * 2]
        bp3 = data[offset + 16 + y * 2 + 1]
        for x in range(8):
            bit = 7 - x
            c = (
                ((bp0 >> bit) & 1)
                | (((bp1 >> bit) & 1) << 1)
                | (((bp2 >> bit) & 1) << 2)
                | (((bp3 >> bit) & 1) << 3)
            )
            pixels[y * 8 + x] = c
    return pixels


class GfxReplacerApp(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("Lamborghini American Recomp — Editor Gráfico")
        self.geometry("860x620")
        self.configure(bg="#181a20")

        style = ttk.Style(self)
        style.theme_use("clam")
        style.configure("TNotebook", background="#181a20", borderwidth=0)
        style.configure("TNotebook.Tab", background="#252830", foreground="#e0e0e0", padding=(14, 6))
        style.map("TNotebook.Tab", background=[("selected", "#d4a017")], foreground=[("selected", "#111111")])
        style.configure("TFrame", background="#181a20")
        style.configure("TLabel", background="#181a20", foreground="#e6e6e6")
        style.configure("TButton", background="#2d323e", foreground="#ffffff", padding=(10, 6))

        self.title_img_path = tk.StringVar()
        self.rom_path = tk.StringVar(value=DEFAULT_ROM if os.path.exists(DEFAULT_ROM) else "")
        self.rom_offset = tk.StringVar(value="0x00000")
        self.tile_img_path = tk.StringVar()

        self._preview_tk = None
        self._rom_tk = None
        self._tile_tk = None

        notebook = ttk.Notebook(self)
        notebook.pack(fill="both", expand=True, padx=12, pady=(12, 6))

        tab_title = ttk.Frame(notebook)
        tab_rom = ttk.Frame(notebook)
        tab_layers = ttk.Frame(notebook)
        notebook.add(tab_title, text="Tela de Título (Launcher / Android)")
        notebook.add(tab_rom, text="Gráficos da ROM (Tiles SNES 4bpp)")
        notebook.add(tab_layers, text="Mod de Textura (Plano A / Plano B / Sprites)")

        self._build_title_tab(tab_title)
        self._build_rom_tab(tab_rom)
        self._build_layers_tab(tab_layers)

        # Barra inferior com status e deploy Android
        bottom = ttk.Frame(self)
        bottom.pack(fill="x", padx=12, pady=(0, 12))

        self.status_var = tk.StringVar(value="Pronto.")
        ttk.Label(bottom, textvariable=self.status_var).pack(side="left", fill="x", expand=True)

        ttk.Button(
            bottom,
            text="Recompilar APK e Instalar via ADB",
            command=self._build_and_install_apk,
        ).pack(side="right")

    def _build_title_tab(self, parent):
        top = ttk.Frame(parent)
        top.pack(fill="x", padx=10, pady=10)

        ttk.Label(top, text="Imagem (PNG/JPG/TGA):").pack(side="left")
        ttk.Entry(top, textvariable=self.title_img_path, width=55).pack(side="left", padx=8, fill="x", expand=True)
        ttk.Button(top, text="Procurar...", command=self._browse_title_image).pack(side="left")

        self.title_preview_label = ttk.Label(parent, text="Nenhuma imagem selecionada", anchor="center")
        self.title_preview_label.pack(fill="both", expand=True, padx=10, pady=10)

        btns = ttk.Frame(parent)
        btns.pack(fill="x", padx=10, pady=(0, 10))
        ttk.Button(
            btns,
            text="Aplicar Tela de Título (Desktop + Android)",
            command=self._apply_title_image,
        ).pack(side="right")

    def _build_rom_tab(self, parent):
        row1 = ttk.Frame(parent)
        row1.pack(fill="x", padx=10, pady=(10, 4))
        ttk.Label(row1, text="ROM (.smc/.sfc):").pack(side="left")
        ttk.Entry(row1, textvariable=self.rom_path, width=50).pack(side="left", padx=8, fill="x", expand=True)
        ttk.Button(row1, text="Selecionar ROM", command=self._browse_rom).pack(side="left")

        row2 = ttk.Frame(parent)
        row2.pack(fill="x", padx=10, pady=4)
        ttk.Label(row2, text="Offset (hex):").pack(side="left")
        ttk.Entry(row2, textvariable=self.rom_offset, width=12).pack(side="left", padx=6)
        ttk.Button(row2, text="-0x1000", command=lambda: self._step_offset(-0x1000)).pack(side="left", padx=2)
        ttk.Button(row2, text="+0x1000", command=lambda: self._step_offset(0x1000)).pack(side="left", padx=2)
        ttk.Button(row2, text="Visualizar Tiles", command=self._preview_rom_tiles).pack(side="left", padx=8)

        row3 = ttk.Frame(parent)
        row3.pack(fill="x", padx=10, pady=4)
        ttk.Label(row3, text="Nova Imagem (128x128 PNG/JPG):").pack(side="left")
        ttk.Entry(row3, textvariable=self.tile_img_path, width=40).pack(side="left", padx=8, fill="x", expand=True)
        ttk.Button(row3, text="Procurar...", command=self._browse_tile_image).pack(side="left")

        previews = ttk.Frame(parent)
        previews.pack(fill="both", expand=True, padx=10, pady=8)

        self.rom_preview_label = ttk.Label(previews, text="Preview da ROM", anchor="center")
        self.rom_preview_label.pack(side="left", fill="both", expand=True, padx=4)

        self.tile_preview_label = ttk.Label(previews, text="Preview da Nova Imagem (16 cores)", anchor="center")
        self.tile_preview_label.pack(side="right", fill="both", expand=True, padx=4)

        row4 = ttk.Frame(parent)
        row4.pack(fill="x", padx=10, pady=(0, 10))
        ttk.Button(
            row4,
            text="Injetar Tiles na ROM (gera LA_mod.smc e atualiza Android)",
            command=self._inject_rom_tiles,
        ).pack(side="right")

    def _browse_title_image(self):
        path = filedialog.askopenfilename(
            title="Selecionar imagem da Tela de Título",
            filetypes=[("Imagens", "*.png *.jpg *.jpeg *.bmp *.tga"), ("Todos", "*.*")],
        )
        if not path:
            return
        self.title_img_path.set(path)
        try:
            img = Image.open(path).convert("RGBA")
            img.thumbnail((720, 405))
            self._preview_tk = ImageTk.PhotoImage(img)
            self.title_preview_label.configure(image=self._preview_tk, text="")
            self.status_var.set(f"Imagem carregada: {os.path.basename(path)}")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao abrir imagem:\n{exc}")

    def _apply_title_image(self):
        src = self.title_img_path.get().strip()
        if not src or not os.path.exists(src):
            messagebox.showwarning("Aviso", "Selecione uma imagem válida primeiro.")
            return
        try:
            img = Image.open(src).convert("RGBA")
            targets = [
                os.path.join(PROJECT_ROOT, "launcher_assets", "img", "boxart.tga"),
                os.path.join(PROJECT_ROOT, "build", "assets", "img", "boxart.tga"),
                os.path.join(PROJECT_ROOT, "android", "app", "src", "main", "assets", "assets", "img", "boxart.tga"),
            ]
            for dst in targets:
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                img.save(dst, compression=None)
            self.status_var.set("Tela de título atualizada (Desktop + Android).")
            messagebox.showinfo("Sucesso", "Tela de título (boxart.tga) atualizada com sucesso!")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao salvar boxart.tga:\n{exc}")

    def _browse_rom(self):
        path = filedialog.askopenfilename(
            title="Selecionar ROM SNES",
            filetypes=[("SNES ROM", "*.smc *.sfc"), ("Todos", "*.*")],
        )
        if path:
            self.rom_path.set(path)
            self._preview_rom_tiles()

    def _step_offset(self, delta):
        try:
            val = max(0, int(self.rom_offset.get(), 16) + delta)
            self.rom_offset.set(f"0x{val:05X}")
            self._preview_rom_tiles()
        except ValueError:
            pass

    def _preview_rom_tiles(self):
        rom = self.rom_path.get().strip()
        if not rom or not os.path.exists(rom):
            return
        try:
            base = int(self.rom_offset.get(), 16)
            with open(rom, "rb") as f:
                data = f.read()
            cols, rows = 16, 16
            img = Image.new("L", (cols * 8, rows * 8))
            px = img.load()
            for ty in range(rows):
                for tx in range(cols):
                    off = base + (ty * cols + tx) * 32
                    if off + 32 > len(data):
                        continue
                    tile = decode_snes_tile_4bpp(data, off)
                    for y in range(8):
                        for x in range(8):
                            px[tx * 8 + x, ty * 8 + y] = tile[y * 8 + x] * 17
            img = img.resize((256, 256), Image.NEAREST)
            self._rom_tk = ImageTk.PhotoImage(img)
            self.rom_preview_label.configure(image=self._rom_tk, text="")
            self.status_var.set(f"Visualizando tiles 4bpp em 0x{base:05X}")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao ler tiles da ROM:\n{exc}")

    def _browse_tile_image(self):
        path = filedialog.askopenfilename(
            title="Selecionar imagem para tiles 4bpp",
            filetypes=[("Imagens", "*.png *.jpg *.jpeg *.bmp"), ("Todos", "*.*")],
        )
        if not path:
            return
        self.tile_img_path.set(path)
        try:
            img = Image.open(path).convert("RGB").resize((128, 128), Image.NEAREST)
            q = img.quantize(colors=16, method=Image.Quantize.MEDIANCUT)
            prev = q.convert("RGB").resize((256, 256), Image.NEAREST)
            self._tile_tk = ImageTk.PhotoImage(prev)
            self.tile_preview_label.configure(image=self._tile_tk, text="")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao abrir imagem:\n{exc}")

    def _inject_rom_tiles(self):
        rom = self.rom_path.get().strip()
        src = self.tile_img_path.get().strip()
        if not rom or not os.path.exists(rom) or not src or not os.path.exists(src):
            messagebox.showwarning("Aviso", "Selecione a ROM e a nova imagem primeiro.")
            return
        try:
            base = int(self.rom_offset.get(), 16)
            with open(rom, "rb") as f:
                data = bytearray(f.read())
            img = Image.open(src).convert("RGB").resize((128, 128), Image.NEAREST)
            q = img.quantize(colors=16, method=Image.Quantize.MEDIANCUT)
            raw = list(q.getdata())

            for ty in range(16):
                for tx in range(16):
                    off = base + (ty * 16 + tx) * 32
                    if off + 32 > len(data):
                        break
                    block = [raw[(ty * 8 + y) * 128 + (tx * 8 + x)] for y in range(8) for x in range(8)]
                    data[off : off + 32] = encode_snes_tile_4bpp(block)

            out_rom = os.path.join(os.path.dirname(rom), "LA_mod.smc")
            with open(out_rom, "wb") as f:
                f.write(data)
            android_rom = os.path.join(PROJECT_ROOT, "android", "app", "src", "main", "assets", "LA.smc")
            if os.path.isdir(os.path.dirname(android_rom)):
                with open(android_rom, "wb") as f:
                    f.write(data)
            self.status_var.set(f"Tiles gravados em {os.path.basename(out_rom)} e Android assets.")
            messagebox.showinfo("Sucesso", f"ROM modificada salva em:\n{out_rom}")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao injetar tiles:\n{exc}")

    def _build_layers_tab(self, parent):
        self.vram_path = tk.StringVar()
        self.cgram_path = tk.StringVar()
        self.layer_choice = tk.StringVar(value="Plano A (BG1)")
        self._layer_img = None
        self._layer_tk = None

        row1 = ttk.Frame(parent)
        row1.pack(fill="x", padx=10, pady=(10, 4))
        ttk.Label(row1, text="VRAM (.vram.bin):").pack(side="left")
        ttk.Entry(row1, textvariable=self.vram_path, width=36).pack(side="left", padx=6, fill="x", expand=True)
        ttk.Button(row1, text="Abrir VRAM", command=self._browse_vram).pack(side="left")

        row2 = ttk.Frame(parent)
        row2.pack(fill="x", padx=10, pady=4)
        ttk.Label(row2, text="Paleta (.cgram.bin):").pack(side="left")
        ttk.Entry(row2, textvariable=self.cgram_path, width=36).pack(side="left", padx=6, fill="x", expand=True)
        ttk.Button(row2, text="Abrir CGRAM", command=self._browse_cgram).pack(side="left")

        row3 = ttk.Frame(parent)
        row3.pack(fill="x", padx=10, pady=6)
        ttk.Label(row3, text="Camada:").pack(side="left")
        combo = ttk.Combobox(
            row3,
            textvariable=self.layer_choice,
            values=["Plano A (BG1)", "Plano B (BG2)", "Sprites / Carros (OAM)"],
            state="readonly",
            width=24,
        )
        combo.pack(side="left", padx=8)
        ttk.Button(row3, text="Renderizar Camada Completa", command=self._render_layer).pack(side="left", padx=4)
        ttk.Button(row3, text="Exportar PNG para Editar", command=self._export_layer_png).pack(side="right")

        self.layer_preview_label = ttk.Label(
            parent,
            text="Carregue um dump de VRAM + CGRAM do jogo para visualizar Plano A, Plano B ou Sprites coloridos.",
            anchor="center",
        )
        self.layer_preview_label.pack(fill="both", expand=True, padx=10, pady=10)

    def _browse_vram(self):
        path = filedialog.askopenfilename(title="Selecionar VRAM (.vram.bin)", filetypes=[("VRAM", "*.bin"), ("Todos", "*.*")])
        if path:
            self.vram_path.set(path)
            guess_cgram = path.replace(".vram.bin", ".cgram.bin")
            if os.path.exists(guess_cgram) and not self.cgram_path.get():
                self.cgram_path.set(guess_cgram)

    def _browse_cgram(self):
        path = filedialog.askopenfilename(title="Selecionar CGRAM (.cgram.bin)", filetypes=[("CGRAM", "*.bin"), ("Todos", "*.*")])
        if path:
            self.cgram_path.set(path)

    def _load_cgram_palette(self, cgram_file):
        with open(cgram_file, "rb") as f:
            raw = f.read()
        pal = []
        for i in range(0, min(len(raw), 512), 2):
            bgr = raw[i] | (raw[i + 1] << 8)
            r = ((bgr >> 0) & 0x1F) * 255 // 31
            g = ((bgr >> 5) & 0x1F) * 255 // 31
            b = ((bgr >> 10) & 0x1F) * 255 // 31
            pal.append((r, g, b, 255))
        while len(pal) < 256:
            pal.append((0, 0, 0, 255))
        return pal

    def _render_layer(self):
        vram_file = self.vram_path.get().strip()
        cgram_file = self.cgram_path.get().strip()
        if not vram_file or not os.path.exists(vram_file):
            messagebox.showwarning("Aviso", "Selecione um arquivo .vram.bin válido.")
            return
        try:
            with open(vram_file, "rb") as f:
                vram = f.read()
            pal = self._load_cgram_palette(cgram_file) if (cgram_file and os.path.exists(cgram_file)) else [
                (i * 17 % 256, i * 17 % 256, i * 17 % 256, 255) for i in range(256)
            ]
            choice = self.layer_choice.get()
            pal_base = 128 if "Sprites" in choice else (16 if "Plano B" in choice else 0)
            vram_base = 0x8000 if "Sprites" in choice else (0x4000 if "Plano B" in choice else 0x0000)

            cols, rows = 16, 16
            img = Image.new("RGBA", (cols * 8, rows * 8))
            px = img.load()
            for ty in range(rows):
                for tx in range(cols):
                    off = vram_base + (ty * cols + tx) * 32
                    if off + 32 > len(vram):
                        continue
                    tile = decode_snes_tile_4bpp(vram, off)
                    for y in range(8):
                        for x in range(8):
                            idx = tile[y * 8 + x]
                            px[tx * 8 + x, ty * 8 + y] = (0, 0, 0, 0) if idx == 0 else pal[(pal_base + idx) % 256]

            self._layer_img = img
            prev = img.resize((384, 384), Image.NEAREST)
            self._layer_tk = ImageTk.PhotoImage(prev)
            self.layer_preview_label.configure(image=self._layer_tk, text="")
            self.status_var.set(f"{choice} renderizado com paleta CGRAM.")
        except Exception as exc:
            messagebox.showerror("Erro", f"Falha ao renderizar camada:\n{exc}")

    def _export_layer_png(self):
        if self._layer_img is None:
            messagebox.showwarning("Aviso", "Renderize uma camada primeiro.")
            return
        dst = filedialog.asksaveasfilename(
            title="Salvar textura completa como PNG",
            defaultextension=".png",
            filetypes=[("PNG", "*.png")],
        )
        if dst:
            self._layer_img.save(dst)
            self.status_var.set(f"Textura exportada: {os.path.basename(dst)}")

    def _build_and_install_apk(self):
        self.status_var.set("Compilando APK e instalando via ADB...")
        self.update_idletasks()
        android_dir = os.path.join(PROJECT_ROOT, "android")
        apk_path = os.path.join(android_dir, "app", "build", "outputs", "apk", "debug", "app-debug.apk")
        env = os.environ.copy()
        env.setdefault("ANDROID_HOME", os.path.expanduser("~/Android/Sdk"))
        try:
            subprocess.run(["gradle", "-p", android_dir, "assembleDebug"], env=env, check=True)
            subprocess.run(["adb", "install", "-r", apk_path], check=True)
            subprocess.run(
                ["adb", "shell", "am", "start", "-n", "com.retroporting.lamborghini/.MainActivity"],
                check=True,
            )
            self.status_var.set("APK compilado e instalado via ADB com sucesso!")
            messagebox.showinfo("Sucesso", "APK recompilado e instalado no dispositivo!")
        except Exception as exc:
            self.status_var.set("Erro ao compilar/instalar APK.")
            messagebox.showerror("Erro", f"Falha no build/ADB:\n{exc}")


if __name__ == "__main__":
    app = GfxReplacerApp()
    app.mainloop()
