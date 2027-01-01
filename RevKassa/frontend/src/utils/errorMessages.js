// Estonian text for each backend errorCode (backend: infrastructure/error/Error.java). ApiError.message is English
// and meant for developers; the user always sees the text from here. A new Error value needs a line here too.
export const GENERIC_ERROR_MESSAGE = 'Midagi läks valesti. Proovi uuesti.'
export const CONNECTION_ERROR_MESSAGE = 'Serveriga ei saanud ühendust. Kontrolli internetiühendust ja proovi uuesti.'

const MESSAGES_BY_ERROR_CODE = {
  101: 'Kirjet ei leitud.',
  102: 'Andmeid ei leitud.',
  103: 'Kontrolli välju.',
  104: 'Vigane päring. Proovi uuesti.',
  105: 'Keegi muutis vahepeal andmeid. Laadi leht uuesti.',
  111: 'Vale PIN-kood.',
  112: 'Konto ei ole aktiivne. Pöördu admini poole.',
  113: 'Liiga palju valesid PIN-koode. Proovi hiljem uuesti.',
  114: 'Vale e-post või parool.',
  115: 'Sessioon aegus. Logi uuesti sisse.',
  116: 'PIN-koodiga saab sisse logida ainult baari tahvlis.',
  117: 'Liiga palju ebaõnnestunud katseid. Proovi hiljem uuesti.',
  118: 'Ligipääs puudub. Laadi leht uuesti ja proovi uuesti.',
  119: 'Seade on juba tühistatud.',
  120: 'See seade on juba registreeritud.',
  121: 'Link on aegunud või juba kasutatud. Küsi uus link.',
  122: 'Liiga palju päringuid. Proovi hiljem uuesti.',
  123: 'E-kirja ei õnnestunud saata. Proovi hiljem uuesti.',
  124: 'Praegune parool on vale.',
  125: 'Toode on loendis kaks korda.',
  126: 'Mõni toode ei ole enam müügil.',
  127: 'Hinnad muutusid. Kontrolli uut summat ja kinnita uuesti.',
  128: 'See ost on juba tagasi võetud.',
  129: 'Ostu saab tagasi võtta ainult 10 minuti jooksul.',
  130: 'Sellist toodet ei ole.',
  131: 'Makse andmed on veel seadistamata.',
  132: 'See makse on juba kinnitatud või tagasi lükatud.',
  133: 'See e-post on juba teisel liikmel kasutusel.',
  134: 'Vähemalt üks aktiivne admin peab alles jääma.',
  135: 'Selle nimega tase on juba olemas.',
  136: 'Tase on kasutusel, võta see kasutusest maha.',
  137: 'Vähemalt üks tase peab jääma aktiivseks.',
  138: 'See tase on kasutusest maha võetud.',
  141: 'See tasu on juba tühistatud.',
  142: 'Alguskuupäev ei tohi olla lõpukuupäevast hilisem.',
  143: 'Praegune PIN-kood on vale.',
  144: 'Seda PIN-koodi ei saa kasutada. Vali teine.',
  145: 'Uus PIN-kood peab olema eelmisest erinev.',
  146: 'Sellel liikmel ei ole võlga, mille kohta arve saata.',
  147: 'See arve on juba saadetud.',
  148: 'Üritus on lõpetatud või tühistatud ja seda ei saa enam muuta.',
  149: 'Üritus on juba avaldatud.',
  150: 'Üritus ei ole avaldatud.',
  151: 'Üritusel on osalejad, seda ei saa avaldamata olekusse tagasi viia.',
  152: 'See liige on üritusest juba eemaldatud.',
  153: 'Registreerimine on suletud.',
  154: 'Oled juba kirjas.',
  155: 'Registreerumiseks logi oma seadmes sisse e-posti ja parooliga.',
  156: 'Abiline pole seadistatud.',
  157: 'Abiline ei vastanud. Proovi hiljem uuesti.',
  158: 'Tänased küsimused on otsas, proovi homme.',
  159: 'See fail ei sobi pildiks. Vali JPEG-, PNG- või WebP-pilt (kuni 5 MB).',
  160: 'Kassas pole nii palju raha. Kui kastis on rohkem, loe kassa enne üle.',
  161: 'Valve leht pole sinu liikmetasemele avatud.',
  162: 'Selle nimega linn on juba olemas.',
  163: 'Vähemalt üks linn peab jääma aktiivseks.',
  164: 'See linn pole aktiivne.',
  165: 'Selle nimega roll on juba olemas.',
  166: 'Iga leht saab rollis olla ainult üks kord.',
  167: 'Sinu rollid ei luba seda.',
  168: 'Liikmel pole e-posti aadressi.',
  169: 'See nimi registris on juba teisel liikmel.',
  170: 'Seda laekumise allikat pole nimekirjas või see on välja lülitatud.',
  171: 'Selle nimega laekumise allikas on juba olemas.',
  172: 'Selle allikaga on juba laekumisi, nime ei saa muuta. Lülita see välja ja lisa uus.',
  173: 'Liikmemaksude nimekiri on vahepeal muutunud. Vaata see üle ja lisa uuesti.',
  174: 'Selle kuu liikmemaks on selles linnas juba lisatud. Vaata nimekiri üle.',
  175: 'See fail ei ole laekuri tabel või on selles mõni leht või veerg puudu.',
  176: 'Mõnda tabeli rida ei saa importida. Paranda need tabelis ja kontrolli uuesti.',
  177: 'See ei ole sama fail, mida kontrollisid. Kontrolli uuesti.',
  178: 'Laekuri tabel on juba imporditud.',
  179: 'Laekuri tabelit pole veel imporditud.',
  180: 'Tabeli ja rakenduse paralleelne kasutus on lõpetatud.',
  181: 'Read on pärast võrdlust muutunud. Võrdle uuesti.',
  182: 'See repart on juba lisatud.',
  500: GENERIC_ERROR_MESSAGE
}

export function getErrorMessage(errorCode) {
  return MESSAGES_BY_ERROR_CODE[errorCode] || GENERIC_ERROR_MESSAGE
}

// For an axios error: no response means the request never reached the server (network down, server stopped)
export function getErrorMessageFor(error) {
  if (!error.response) {
    return CONNECTION_ERROR_MESSAGE
  }
  return getErrorMessage(error.response.data && error.response.data.errorCode)
}
