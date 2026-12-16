package com.liro.data.remote.youtube

/**
 * «Top 100 Songs <país>» de YouTube Music Charts por código ISO de país: las playlists que publica el canal
 * «YouTube Music Global Charts» (UCrKZcyOJVWnJ60zM1XWllNw, pestaña Playlists), que YouTube actualiza cada semana.
 * La búsqueda no las encuentra y el ranking de charts.youtube.com no responde fuera de su web: por eso van fijas.
 * shortcut: lista copiada a mano el 2026-12-15; si YouTube añade países, volver a sacarla de ese canal.
 */
internal val TOP_SONGS_BY_COUNTRY = mapOf(
    "AR" to "PL4fGSI1pDJn4Kd7YEG9LbUqvt64PLs9Fo", // Argentina
    "AU" to "PL4fGSI1pDJn7xvYy-bP6UFeG5tITQgScd", // Australia
    "AT" to "PL4fGSI1pDJn6fFTVP30alDfSDAkEtHaNr", // Austria
    "BE" to "PL4fGSI1pDJn64Up8Ds5BXizLBFZ922jHj", // Belgium
    "BO" to "PL4fGSI1pDJn5Vi4RJX33LnETbjMhmPc9V", // Bolivia
    "BR" to "PL4fGSI1pDJn7rGBE8kEC0CqTa1nMh9AKB", // Brazil
    "CA" to "PL4fGSI1pDJn57Q7WbODbmXjyjgXi0BTyD", // Canada
    "CL" to "PL4fGSI1pDJn777t00zYu_BKjXHUdhkXH9", // Chile
    "CO" to "PL4fGSI1pDJn6CW97F1vSZOkoU7k7VsYk9", // Colombia
    "CR" to "PL4fGSI1pDJn6U9fUfBkfy3uyXE7Rtvo4b", // Costa Rica
    "CZ" to "PL4fGSI1pDJn5wV1AgglmIN_8okwTkz9WT", // Czechia
    "DK" to "PL4fGSI1pDJn51jFsgXEIR7WdKBychJiMU", // Denmark
    "DO" to "PL4fGSI1pDJn4C36SQoHh9fII-EXde2i3k", // Dominican Republic
    "EC" to "PL4fGSI1pDJn7K4bdLZJ5GppzLDAihF58q", // Ecuador
    "EG" to "PL4fGSI1pDJn510j-1L8bMgKTyeRwPrXWY", // Egypt
    "SV" to "PL4fGSI1pDJn6ALv-WRypOl0nGaLgtW6nC", // El Salvador
    "EE" to "PL4fGSI1pDJn7uCBUO9GemJda1xfqmvV7_", // Estonia
    "FI" to "PL4fGSI1pDJn4T5TECl_90hfJsPUu1yi2y", // Finland
    "FR" to "PL4fGSI1pDJn7bK3y1Hx-qpHBqfr6cesNs", // France
    "DE" to "PL4fGSI1pDJn6KpOXlp0MH8qA9tngXaUJ-", // Germany
    "GT" to "PL4fGSI1pDJn7NCQ_U0nwlhidgZ8E3uBQw", // Guatemala
    "HN" to "PL4fGSI1pDJn5ZVtAKP9-OKnn09CJ-Znpt", // Honduras
    "HK" to "PL4fGSI1pDJn4jXaIjA8PNyOkIBmMWjNF9", // Hong Kong
    "HU" to "PL4fGSI1pDJn6K3QY1nHyhOGQqNCBGbMKi", // Hungary
    "IS" to "PL4fGSI1pDJn6pwJw_mb31TUqc9C_gpskG", // Iceland
    "IN" to "PL4fGSI1pDJn4pTWyM3t61lOyZ6_4jcNOw", // India
    "ID" to "PL4fGSI1pDJn5ObxTlEPlkkornHXUiKX1z", // Indonesia
    "IE" to "PL4fGSI1pDJn5S_UFt83P-RlBC4CR3JYuo", // Ireland
    "IL" to "PL4fGSI1pDJn4ECcNLNscMAPND-Degbd5N", // Israel
    "IT" to "PL4fGSI1pDJn5JiDypHxveEplQrd7XQMlX", // Italy
    "JP" to "PL4fGSI1pDJn4-UIb6RKHdxam-oAUULIGB", // Japan
    "KE" to "PL4fGSI1pDJn7z-3xqv1Ujjobcy2pjpZAA", // Kenya
    "LU" to "PL4fGSI1pDJn4ie_xg2ndQYSEeZrFYvkQf", // Luxembourg
    "MY" to "PL4fGSI1pDJn75jVGfyUmvCNB21v_Z4-b-", // Malaysia
    "MX" to "PL4fGSI1pDJn6fko1AmNa_pdGPZr5ROFvd", // Mexico
    "NL" to "PL4fGSI1pDJn7CXu1B1U0lYQ0qfPB9TVfa", // Netherlands
    "NZ" to "PL4fGSI1pDJn6SZ8psSiS6j-QgUACJK4gC", // New Zealand
    "NI" to "PL4fGSI1pDJn7eCAxG3AuCuottnW_D5C5w", // Nicaragua
    "NG" to "PL4fGSI1pDJn6Au0oeuQPsd1iFyiU8Br9I", // Nigeria
    "NO" to "PL4fGSI1pDJn7ywehQhyuuPWo3ayrdSOHn", // Norway
    "PA" to "PL4fGSI1pDJn4G4B-V4UTrxD7l5mE9cPS-", // Panama
    "PY" to "PL4fGSI1pDJn5G0B8V2PSgs7O9EA4gF5m_", // Paraguay
    "PE" to "PL4fGSI1pDJn4k5jOJjYpq8pluME-gNAnh", // Peru
    "PH" to "PL4fGSI1pDJn4TGgtEDLeFOonvba_jrsdc", // Philippines
    "PL" to "PL4fGSI1pDJn68fmsRw9f6g-NzU5UA45v1", // Poland
    "PT" to "PL4fGSI1pDJn7H0X0bZN4C-I6YeldOvPku", // Portugal
    "RO" to "PL4fGSI1pDJn5G2T6hrqwSS7ajUA7y4S5l", // Romania
    "RU" to "PL4fGSI1pDJn5C8dBiYt0BTREyCHbZ47qc", // Russia
    "SA" to "PL4fGSI1pDJn7xNK-XdqvCsqa7I8Nx3IyW", // Saudi Arabia
    "RS" to "PL4fGSI1pDJn79dpGvfySMY9w43BluD4lI", // Serbia
    "SG" to "PL4fGSI1pDJn4o2QztY4I1iUtmlVWVp8Ta", // Singapore
    "ZA" to "PL4fGSI1pDJn7xvqMZR_9OgljLcMQpuKXN", // South Africa
    "KR" to "PL4fGSI1pDJn6jXS_Tv_N9B8Z0HTRVJE0m", // South Korea
    "ES" to "PL4fGSI1pDJn6sMPCoD7PdSlEgyUylgxuT", // Spain
    "SE" to "PL4fGSI1pDJn7S_JFSuBHol2RH9WphaqzS", // Sweden
    "CH" to "PL4fGSI1pDJn6Nhmcqn4xr769wwoMmS3DI", // Switzerland
    "TW" to "PL4fGSI1pDJn68Qgd3kW_hKrqMhxAHz62W", // Taiwan
    "TZ" to "PL4fGSI1pDJn4CI0qH2JZYs2qGXo1itpCG", // Tanzania
    "TH" to "PL4fGSI1pDJn5gHpWhR17s41BbppFJFf08", // Thailand
    "TR" to "PL4fGSI1pDJn5tdVDtIAZArERm_vv4uFCR", // Turkey
    "UG" to "PL4fGSI1pDJn56127QXqxGADbedOpL5z5R", // Uganda
    "UA" to "PL4fGSI1pDJn4E_HoW5HB-w5vFPkYfo3dB", // Ukraine
    "AE" to "PL4fGSI1pDJn71VxNxT-PpECxHCVv8T-oX", // United Arab Emirates
    "GB" to "PL4fGSI1pDJn6_f5P3MnzXg9l3GDfnSlXa", // United Kingdom
    "US" to "PL4fGSI1pDJn6O1LS0XSdF3RyO0Rq_LDeI", // United States
    "UY" to "PL4fGSI1pDJn5caN5mlO8NWCPSyuHkQANg", // Uruguay
    "VN" to "PL4fGSI1pDJn4bRKr6tjRWaGlqRg_zY_is", // Vietnam
    "ZW" to "PL4fGSI1pDJn7PWidyUayXX6-josrejRMG", // Zimbabwe
)
