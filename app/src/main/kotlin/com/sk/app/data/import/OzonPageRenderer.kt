package com.sk.app.data.import

import android.content.Context

/**
 * Рендерер страниц Ozon.
 *
 * Карточка читается через браузерный движок: обычный HTTP-запрос к Ozon
 * возвращает проверочную страницу, а не карточку товара.
 *
 * Вся механика загрузки — в [BrowserPageRenderer]; здесь только подсказки,
 * нужные именно Ozon.
 */
class OzonPageRenderer(context: Context) : BrowserPageRenderer(context) {

    override val hintsScript: String = HINTS_SCRIPT

    companion object {
        /**
         * Подсказки из отрисованной страницы: видимый текст, цена, фотографии и
         * название товара из «облегчённой» карточки.
         */
        private const val HINTS_SCRIPT = "(function(){try{" +
            "function isOzonImage(s){if(!s||s.indexOf('http')!==0)return false;" +
            "if(!(s.indexOf('ozone.ru')>=0||s.indexOf('ozon.ru')>=0))return false;" +
            "return s.toLowerCase().indexOf('logo')<0;}" +
            "var text=document.body?document.body.innerText:'';" +
            "var priceText='';var p=document.querySelector('[data-widget*=\"Price\"]')||" +
            "document.querySelector('[class*=\"tsPrice\"]');" +
            "if(p){priceText=(p.innerText||p.textContent||'').slice(0,120);}" +
            "var liteTitle='';var lite=document.querySelector('[data-widget=\"webOutOfStock\"]');" +
            "var liteImages=[];var galleryImages=[];var images=[];" +
            "if(lite){var spans=lite.querySelectorAll('span');" +
            "for(var i=0;i<spans.length;i++){var t=(spans[i].innerText||'').trim();" +
            "if(t.length>12 && t.length<400 && t.indexOf('₽')<0){liteTitle=t;break;}}}" +
            "var gal=document.querySelector('[data-widget*=\"webGallery\"]');" +
            "if(gal){var gi=gal.querySelectorAll('img');" +
            "for(var g=0;g<gi.length && galleryImages.length<12;g++){" +
            "var gs=gi[g].currentSrc||gi[g].src||'';if(isOzonImage(gs)){galleryImages.push(gs);}}}" +
            "if(lite){var li=lite.querySelectorAll('img');" +
            "for(var l=0;l<li.length && liteImages.length<6;l++){" +
            "var ls=li[l].currentSrc||li[l].src||'';if(isOzonImage(ls)){liteImages.push(ls);}}}" +
            "var is=document.querySelectorAll('img');" +
            "for(var j=0;j<is.length && images.length<24;j++){" +
            "var s=is[j].currentSrc||is[j].src||'';if(isOzonImage(s)){images.push(s);}}" +
            "return JSON.stringify({text:text.slice(0,6000),priceText:priceText,liteTitle:liteTitle," +
            "images:images,galleryImages:galleryImages,liteImages:liteImages});" +
            "}catch(e){return JSON.stringify({text:''});}})()"
    }
}
