using System.Diagnostics;
using System.Globalization;
using System.Net.Http;
using System.Speech.Recognition;
using System.Speech.Synthesis;
using System.Text;
using System.Text.Json;

ApplicationConfiguration.Initialize();
Application.Run(new JarvisWindow());

sealed class ChatLine
{
    public string Text { get; set; } = "";
    public bool IsJarvis { get; set; }
}

sealed class JarvisWindow : Form
{
    readonly string dataDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "JARVIS-AI");
    readonly string settingsPath;
    readonly string historyPath;
    readonly RichTextBox transcript = new();
    readonly TextBox messageBox = new();
    readonly TextBox endpointBox = new();
    readonly TextBox tokenBox = new() { UseSystemPasswordChar = true };
    readonly Label status = new();
    readonly Button sendButton = new();
    readonly HttpClient http = new() { Timeout = TimeSpan.FromSeconds(35) };
    readonly SpeechSynthesizer speaker = new();
    SpeechRecognitionEngine? listener;
    bool listening;
    List<ChatLine> history = new();

    public JarvisWindow()
    {
        Directory.CreateDirectory(dataDir);
        settingsPath = Path.Combine(dataDir, "settings.json");
        historyPath = Path.Combine(dataDir, "history.json");
        Text = "J.A.R.V.I.S. — Personal AI";
        Width = 900; Height = 700; MinimumSize = new Size(650, 520);
        BackColor = Color.FromArgb(5, 15, 28); ForeColor = Color.White;
        Font = new Font("Segoe UI", 10);
        BuildUi();
        LoadData();
        FormClosing += (_, _) => { try { listener?.RecognizeAsyncCancel(); listener?.Dispose(); } catch { } speaker.Dispose(); http.Dispose(); };
        try { speaker.SelectVoiceByHints(VoiceGender.Male, VoiceAge.Adult, 0, new CultureInfo("ru-RU")); } catch { }
    }

    void BuildUi()
    {
        var header = new Panel { Dock = DockStyle.Top, Height = 92, BackColor = Color.FromArgb(10, 34, 53), Padding = new Padding(20) };
        var title = new Label { Text = "J.A.R.V.I.S.", ForeColor = Color.FromArgb(85, 223, 255), Font = new Font("Segoe UI", 22, FontStyle.Bold), AutoSize = true, Location = new Point(18, 8) };
        status.Text = "СИСТЕМА ГОТОВА"; status.ForeColor = Color.FromArgb(140, 180, 200); status.AutoSize = true; status.Location = new Point(22, 54);
        header.Controls.Add(title); header.Controls.Add(status);
        Controls.Add(header);

        var bottom = new Panel { Dock = DockStyle.Bottom, Height = 145, BackColor = Color.FromArgb(10, 30, 47), Padding = new Padding(14) };
        endpointBox.Dock = DockStyle.Top; endpointBox.Height = 30; endpointBox.PlaceholderText = "HTTPS URL JARVIS API";
        tokenBox.Dock = DockStyle.Fill; tokenBox.PlaceholderText = "Токен доступа (не сохраняется)";
        var saveEndpoint = MakeButton("СОХРАНИТЬ URL", 135);
        saveEndpoint.Dock = DockStyle.Right;
        saveEndpoint.Click += (_, _) => SaveSettings();
        var endpointRow = new Panel { Dock = DockStyle.Top, Height = 66 };
        var tokenRow = new Panel { Dock = DockStyle.Bottom, Height = 30 };
        tokenRow.Controls.Add(tokenBox);
        endpointRow.Controls.Add(endpointBox); endpointRow.Controls.Add(saveEndpoint); endpointRow.Controls.Add(tokenRow);
        var inputRow = new Panel { Dock = DockStyle.Bottom, Height = 52 };
        messageBox.Dock = DockStyle.Fill; messageBox.Font = new Font("Segoe UI", 12); messageBox.BackColor = Color.FromArgb(17, 42, 62); messageBox.ForeColor = Color.White;
        sendButton.Text = "ОТПРАВИТЬ"; sendButton.Width = 125; sendButton.Dock = DockStyle.Right; sendButton.BackColor = Color.FromArgb(15, 100, 130); sendButton.ForeColor = Color.White; sendButton.FlatStyle = FlatStyle.Flat;
        sendButton.Click += async (_, _) => await SendMessage();
        var voice = MakeButton("🎙 ГОЛОС", 110); voice.Dock = DockStyle.Right; voice.Click += (_, _) => StartVoice();
        inputRow.Controls.Add(messageBox); inputRow.Controls.Add(sendButton); inputRow.Controls.Add(voice);
        bottom.Controls.Add(inputRow); bottom.Controls.Add(endpointRow);
        Controls.Add(bottom);

        transcript.Dock = DockStyle.Fill; transcript.ReadOnly = true; transcript.BackColor = Color.FromArgb(5, 15, 28); transcript.ForeColor = Color.White;
        transcript.BorderStyle = BorderStyle.None; transcript.Font = new Font("Segoe UI", 11); transcript.Padding = new Padding(18);
        Controls.Add(transcript);
    }

    Button MakeButton(string text, int width) => new() { Text = text, Width = width, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(16, 62, 88), ForeColor = Color.FromArgb(85, 223, 255) };

    void LoadData()
    {
        try {
            if (File.Exists(settingsPath)) endpointBox.Text = JsonDocument.Parse(File.ReadAllText(settingsPath)).RootElement.GetProperty("endpoint").GetString() ?? "";
            if (File.Exists(historyPath)) history = JsonSerializer.Deserialize<List<ChatLine>>(File.ReadAllText(historyPath)) ?? new();
        } catch { history = new(); }
        if (history.Count == 0) history.Add(new ChatLine { Text = "Добрый день. Я JARVIS. Чем могу помочь?", IsJarvis = true });
        foreach (var line in history) AppendLine(line);
        SaveHistory();
    }

    void SaveSettings() {
        File.WriteAllText(settingsPath, JsonSerializer.Serialize(new { endpoint = endpointBox.Text.Trim() }));
        status.Text = "НАСТРОЙКИ СОХРАНЕНЫ";
    }

    void SaveHistory() {
        if (history.Count > 100) history = history.TakeLast(100).ToList();
        File.WriteAllText(historyPath, JsonSerializer.Serialize(history));
    }

    void AppendLine(ChatLine line) {
        transcript.SelectionColor = line.IsJarvis ? Color.FromArgb(85, 223, 255) : Color.FromArgb(170, 220, 240);
        transcript.AppendText((line.IsJarvis ? "JARVIS  " : "ВЫ  ") + line.Text + Environment.NewLine + Environment.NewLine);
        transcript.SelectionColor = Color.White;
        transcript.ScrollToCaret();
    }

    async Task SendMessage() {
        var text = messageBox.Text.Trim();
        if (text.Length == 0) return;
        messageBox.Clear();
        AddLine(text, false);
        sendButton.Enabled = false;
        try {
            var local = LocalCommand(text);
            var answer = local ?? await AskServer(text);
            AddLine(answer, true);
            try { speaker.SpeakAsyncCancelAll(); speaker.SpeakAsync(answer); } catch { }
            status.Text = local != null ? "ЛОКАЛЬНАЯ КОМАНДА ВЫПОЛНЕНА" : "ОТВЕТ ПОЛУЧЕН";
        } catch (Exception ex) {
            AddLine("Ошибка: " + ex.Message, true); status.Text = "ОШИБКА";
        } finally { sendButton.Enabled = true; }
    }

    void AddLine(string text, bool fromJarvis) {
        var line = new ChatLine { Text = text, IsJarvis = fromJarvis };
        history.Add(line); AppendLine(line); SaveHistory();
    }

    string? LocalCommand(string text) {
        var q = text.ToLowerInvariant();
        if (q.Contains("привет")) return "Здравствуйте. Система JARVIS активна.";
        if (q.Contains("время")) return "Сейчас " + DateTime.Now.ToString("HH:mm");
        if (q.Contains("дата") || q.Contains("число")) return "Сегодня " + DateTime.Now.ToString("d MMMM yyyy", new CultureInfo("ru-RU"));
        if (q.Contains("блокнот")) { Process.Start("notepad.exe"); return "Открываю Блокнот."; }
        if (q.Contains("калькулятор")) { Process.Start("calc.exe"); return "Открываю калькулятор."; }
        if (q.Contains("проводник")) { Process.Start("explorer.exe"); return "Открываю Проводник."; }
        if (q.Contains("браузер") || q.Contains("интернет")) { Process.Start(new ProcessStartInfo("https://www.google.com") { UseShellExecute = true }); return "Открываю браузер."; }
        if (q.Contains("помощь")) return "Могу сообщить дату и время, открыть браузер, Блокнот, калькулятор и Проводник. Для свободного ИИ-диалога укажи HTTPS API URL.";
        return null;
    }

    async Task<string> AskServer(string text) {
        var url = endpointBox.Text.Trim();
        if (!url.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
            return "Для свободного ИИ-чата укажи HTTPS URL JARVIS API в верхнем поле. API-ключ должен храниться на сервере, не в приложении.";
        var payload = new {
            message = text,
            history = history.TakeLast(21).SkipLast(1).Select(x => new { role = x.IsJarvis ? "assistant" : "user", content = x.Text })
        };
        using var body = new StringContent(JsonSerializer.Serialize(payload), Encoding.UTF8, "application/json");
        using var request = new HttpRequestMessage(HttpMethod.Post, url) { Content = body };
        if (!string.IsNullOrWhiteSpace(tokenBox.Text)) request.Headers.Authorization = new System.Net.Http.Headers.AuthenticationHeaderValue("Bearer", tokenBox.Text.Trim());
        using var response = await http.SendAsync(request);
        var json = await response.Content.ReadAsStringAsync();
        response.EnsureSuccessStatusCode();
        using var doc = JsonDocument.Parse(json);
        return doc.RootElement.GetProperty("reply").GetString() ?? "Пустой ответ сервера.";
    }

    void StartVoice() {
        try {
            if (listening && listener != null) {
                listener.RecognizeAsyncCancel();
                listening = false;
                status.Text = "ГОЛОСОВОЙ ВВОД ОСТАНОВЛЕН";
                return;
            }
            listener?.Dispose();
            listener = new SpeechRecognitionEngine(new CultureInfo("ru-RU"));
            listener.SetInputToDefaultAudioDevice();
            listener.LoadGrammar(new DictationGrammar());
            listener.SpeechRecognized += (_, e) => {
                if (e.Result.Confidence < 0.55) return;
                BeginInvoke(new Action(async () => { messageBox.Text = e.Result.Text; await SendMessage(); }));
            };
            listener.RecognizeAsync(RecognizeMode.Multiple);
            listening = true;
            status.Text = "СЛУШАЮ… (НАЖМИ ГОЛОС ЕЩЁ РАЗ ДЛЯ ОСТАНОВКИ)";
        } catch {
            status.Text = "РУССКИЙ ПАКЕТ РАСПОЗНАВАНИЯ РЕЧИ НЕ НАЙДЕН В WINDOWS";
        }
    }
}
