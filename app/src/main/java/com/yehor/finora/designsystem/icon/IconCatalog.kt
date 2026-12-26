package com.yehor.finora.designsystem.icon

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.R

/** One user-content icon: the symbol and its readable name (search, TalkBack). */
class IconEntry(val symbol: MaterialSymbol, @StringRes val label: Int)

/**
 * Maps the stable keys of [IconKeys] to symbols. Unknown or null keys render the default icon.
 * Same line style as [AppIcons].
 */
object IconCatalog {

    private val icons: Map<String, IconEntry> = mapOf(
        "wallet" to IconEntry(MaterialSymbols.AccountBalanceWallet, R.string.icon_wallet),
        "bank" to IconEntry(MaterialSymbols.AccountBalance, R.string.icon_bank),
        "card" to IconEntry(MaterialSymbols.CreditCard, R.string.icon_card),
        "cash" to IconEntry(MaterialSymbols.Money, R.string.icon_cash),
        "savings" to IconEntry(MaterialSymbols.Savings, R.string.icon_savings),
        "investments" to IconEntry(MaterialSymbols.TrendingUp, R.string.icon_investments),
        "business" to IconEntry(MaterialSymbols.Domain, R.string.icon_business),
        "phone" to IconEntry(MaterialSymbols.Mobile3, R.string.icon_phone),
        "restaurant" to IconEntry(MaterialSymbols.Restaurant, R.string.icon_restaurant),
        "coffee" to IconEntry(MaterialSymbols.LocalCafe, R.string.icon_coffee),
        "home" to IconEntry(MaterialSymbols.Home, R.string.icon_home),
        "car" to IconEntry(MaterialSymbols.DirectionsCar, R.string.icon_car),
        "bus" to IconEntry(MaterialSymbols.DirectionsBus, R.string.icon_bus),
        "flight" to IconEntry(MaterialSymbols.Flight, R.string.icon_flight),
        "shopping" to IconEntry(MaterialSymbols.ShoppingBag, R.string.icon_shopping),
        "entertainment" to IconEntry(MaterialSymbols.Movie, R.string.icon_entertainment),
        "health" to IconEntry(MaterialSymbols.LocalHospital, R.string.icon_health),
        "fitness" to IconEntry(MaterialSymbols.FitnessCenter, R.string.icon_fitness),
        "pets" to IconEntry(MaterialSymbols.Pets, R.string.icon_pets),
        "school" to IconEntry(MaterialSymbols.School, R.string.icon_school),
        "repairs" to IconEntry(MaterialSymbols.Build, R.string.icon_repairs),
        "subscriptions" to IconEntry(MaterialSymbols.Subscriptions, R.string.icon_subscriptions),
        "fees" to IconEntry(MaterialSymbols.ReceiptLong, R.string.icon_fees),
        "freelance" to IconEntry(MaterialSymbols.Computer, R.string.icon_freelance),
        "gift" to IconEntry(MaterialSymbols.Redeem, R.string.icon_gift),
        "refund" to IconEntry(MaterialSymbols.Replay, R.string.icon_refund),
        "transfer" to IconEntry(MaterialSymbols.SwapHoriz, R.string.icon_transfer),
        "exchange" to IconEntry(MaterialSymbols.CurrencyExchange, R.string.icon_exchange),
        "other" to IconEntry(MaterialSymbols.Category, R.string.icon_other),
        "groceries" to IconEntry(MaterialSymbols.ShoppingCart, R.string.icon_groceries),
        "bakery" to IconEntry(MaterialSymbols.BakeryDining, R.string.icon_bakery),
        "bar" to IconEntry(MaterialSymbols.LocalBar, R.string.icon_bar),
        "delivery" to IconEntry(MaterialSymbols.Moped, R.string.icon_delivery),
        "fast_food" to IconEntry(MaterialSymbols.Fastfood, R.string.icon_fast_food),
        "hygiene" to IconEntry(MaterialSymbols.Soap, R.string.icon_hygiene),
        "language" to IconEntry(MaterialSymbols.Translate, R.string.icon_language),
        "pizza" to IconEntry(MaterialSymbols.LocalPizza, R.string.icon_pizza),
        "dessert" to IconEntry(MaterialSymbols.Icecream, R.string.icon_dessert),
        "fuel" to IconEntry(MaterialSymbols.LocalGasStation, R.string.icon_fuel),
        "train" to IconEntry(MaterialSymbols.Train, R.string.icon_train),
        "taxi" to IconEntry(MaterialSymbols.LocalTaxi, R.string.icon_taxi),
        "bike" to IconEntry(MaterialSymbols.PedalBike, R.string.icon_bike),
        "scooter" to IconEntry(MaterialSymbols.ElectricScooter, R.string.icon_scooter),
        "motorcycle" to IconEntry(MaterialSymbols.TwoWheeler, R.string.icon_motorcycle),
        "parking" to IconEntry(MaterialSymbols.LocalParking, R.string.icon_parking),
        "ev_charging" to IconEntry(MaterialSymbols.EvStation, R.string.icon_ev_charging),
        "car_repair" to IconEntry(MaterialSymbols.CarRepair, R.string.icon_car_repair),
        "ship" to IconEntry(MaterialSymbols.DirectionsBoat, R.string.icon_ship),
        "rent" to IconEntry(MaterialSymbols.Apartment, R.string.icon_rent),
        "utilities" to IconEntry(MaterialSymbols.Lightbulb, R.string.icon_utilities),
        "water" to IconEntry(MaterialSymbols.WaterDrop, R.string.icon_water),
        "gas" to IconEntry(MaterialSymbols.LocalFireDepartment, R.string.icon_gas),
        "internet" to IconEntry(MaterialSymbols.Wifi, R.string.icon_internet),
        "tv" to IconEntry(MaterialSymbols.Tv, R.string.icon_tv),
        "furniture" to IconEntry(MaterialSymbols.Chair, R.string.icon_furniture),
        "cleaning" to IconEntry(MaterialSymbols.CleaningServices, R.string.icon_cleaning),
        "garden" to IconEntry(MaterialSymbols.Yard, R.string.icon_garden),
        "kitchen" to IconEntry(MaterialSymbols.Kitchen, R.string.icon_kitchen),
        "clothing" to IconEntry(MaterialSymbols.Checkroom, R.string.icon_clothing),
        "electronics" to IconEntry(MaterialSymbols.Devices, R.string.icon_electronics),
        "beauty" to IconEntry(MaterialSymbols.Spa, R.string.icon_beauty),
        "jewelry" to IconEntry(MaterialSymbols.Diamond, R.string.icon_jewelry),
        "books" to IconEntry(MaterialSymbols.MenuBook, R.string.icon_books),
        "pharmacy" to IconEntry(MaterialSymbols.Medication, R.string.icon_pharmacy),
        "doctor" to IconEntry(MaterialSymbols.MedicalServices, R.string.icon_doctor),
        "mental_health" to IconEntry(MaterialSymbols.SelfImprovement, R.string.icon_mental_health),
        "vaccine" to IconEntry(MaterialSymbols.Vaccines, R.string.icon_vaccine),
        "courses" to IconEntry(MaterialSymbols.Book, R.string.icon_courses),
        "kids" to IconEntry(MaterialSymbols.ChildCare, R.string.icon_kids),
        "toys" to IconEntry(MaterialSymbols.Toys, R.string.icon_toys),
        "baby" to IconEntry(MaterialSymbols.Crib, R.string.icon_baby),
        "music" to IconEntry(MaterialSymbols.MusicNote, R.string.icon_music),
        "games" to IconEntry(MaterialSymbols.SportsEsports, R.string.icon_games),
        "sports" to IconEntry(MaterialSymbols.SportsSoccer, R.string.icon_sports),
        "travel" to IconEntry(MaterialSymbols.Luggage, R.string.icon_travel),
        "hotel" to IconEntry(MaterialSymbols.Hotel, R.string.icon_hotel),
        "beach" to IconEntry(MaterialSymbols.BeachAccess, R.string.icon_beach),
        "camera" to IconEntry(MaterialSymbols.PhotoCamera, R.string.icon_camera),
        "events" to IconEntry(MaterialSymbols.Celebration, R.string.icon_events),
        "tickets" to IconEntry(MaterialSymbols.ConfirmationNumber, R.string.icon_tickets),
        "hiking" to IconEntry(MaterialSymbols.Hiking, R.string.icon_hiking),
        "charity" to IconEntry(MaterialSymbols.VolunteerActivism, R.string.icon_charity),
        "haircut" to IconEntry(MaterialSymbols.ContentCut, R.string.icon_haircut),
        "laundry" to IconEntry(MaterialSymbols.LocalLaundryService, R.string.icon_laundry),
        "family" to IconEntry(MaterialSymbols.FamilyRestroom, R.string.icon_family),
        "taxes" to IconEntry(MaterialSymbols.RequestQuote, R.string.icon_taxes),
        "insurance" to IconEntry(MaterialSymbols.Shield, R.string.icon_insurance),
        "loan" to IconEntry(MaterialSymbols.CreditScore, R.string.icon_loan),
        "interest" to IconEntry(MaterialSymbols.Percent, R.string.icon_interest),
        "atm" to IconEntry(MaterialSymbols.LocalAtm, R.string.icon_atm),
        "salary" to IconEntry(MaterialSymbols.Payments, R.string.icon_salary),
        "bonus" to IconEntry(MaterialSymbols.Trophy, R.string.icon_bonus),
        "rental_income" to IconEntry(MaterialSymbols.Key, R.string.icon_rental_income),
        "dividends" to IconEntry(MaterialSymbols.PieChart, R.string.icon_dividends),
        "store" to IconEntry(MaterialSymbols.Storefront, R.string.icon_store),
        "favorite" to IconEntry(MaterialSymbols.Favorite, R.string.icon_favorite),
        "flag" to IconEntry(MaterialSymbols.Flag, R.string.icon_flag),
        "pos" to IconEntry(MaterialSymbols.PointOfSale, R.string.icon_pos),
        "deposit" to IconEntry(MaterialSymbols.AddCard, R.string.icon_deposit),
        "euro" to IconEntry(MaterialSymbols.EuroSymbol, R.string.icon_euro),
        "dollar" to IconEntry(MaterialSymbols.AttachMoney, R.string.icon_dollar),
        "brokerage" to IconEntry(MaterialSymbols.CandlestickChart, R.string.icon_brokerage),
        "crypto" to IconEntry(MaterialSymbols.CurrencyBitcoin, R.string.icon_crypto),
        "gold" to IconEntry(MaterialSymbols.Toll, R.string.icon_gold),
        "real_estate" to IconEntry(MaterialSymbols.HomeWork, R.string.icon_real_estate),
        "pension" to IconEntry(MaterialSymbols.Elderly, R.string.icon_pension),
        "gift_card" to IconEntry(MaterialSymbols.Redeem, R.string.icon_gift_card),
        "person" to IconEntry(MaterialSymbols.Person, R.string.icon_person),
    )

    @Composable
    @ReadOnlyComposable
    fun get(key: String?): ImageVector = symbol(key).drawn

    /** Which symbol [key] stands for, for code outside composition. */
    fun symbol(key: String?): MaterialSymbol = icons.getValue(IconKeys.resolve(key)).symbol

    /** Readable name of an icon for search and accessibility. Unknown keys read as the default icon. */
    @StringRes
    fun label(key: String?): Int = icons.getValue(IconKeys.resolve(key)).label

    /** Keys that have a symbol. Must equal [IconKeys.all]; checked by a test. */
    val keys: Set<String> get() = icons.keys
}
