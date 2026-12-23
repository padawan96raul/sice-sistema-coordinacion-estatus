import { ComponentFixture, TestBed } from '@angular/core/testing';

import { HeaderHc } from './header-hc';

describe('HeaderHc', () => {
  let component: HeaderHc;
  let fixture: ComponentFixture<HeaderHc>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HeaderHc]
    })
    .compileComponents();

    fixture = TestBed.createComponent(HeaderHc);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
